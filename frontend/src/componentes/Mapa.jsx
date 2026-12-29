import { useEffect, useRef, useState } from 'react'
import maplibregl from 'maplibre-gl'
import 'maplibre-gl/dist/maplibre-gl.css'
import { CENTRO_SANTO_DOMINGO, estiloBase, mapaDisponible, registrarPmtiles } from './mapaBase.js'
import { useAlRecibir, useEventos } from '../tiemporeal.js'
import { api } from '../api.js'

// H02: mapa propio de Santo Domingo, servido desde la laptop (sin internet).
// Sprint 2: camiones en vivo por WebSocket.
// Sprint 3: zonas de reparto (PostGIS) y pedidos activos con su ubicación.
const SIN_SENAL_MS = 15000 // si un camión no reporta en 15 s, se muestra en gris
const ESTADOS_EN_MAPA = ['PENDIENTE', 'PREPARANDO', 'LISTO', 'EN_CAMINO']

export default function Mapa() {
  const contenedor = useRef(null)
  const mapaRef = useRef(null)
  const marcadores = useRef(new Map()) // placa -> marcador de camión
  const pines = useRef(new Map()) // id de pedido -> marcador de cliente
  const [falta, setFalta] = useState(false)
  const [listo, setListo] = useState(false)
  const [camiones, setCamiones] = useState({}) // placa -> última posición
  const [pedidos, setPedidos] = useState([])
  const [ahora, setAhora] = useState(Date.now())
  const [retrasoMs, setRetrasoMs] = useState(null)

  const conexion = useEventos((m) => {
    if (m.tipo !== 'posicion') return
    const p = m.datos
    setRetrasoMs(Math.max(0, Date.now() - p.recibidoEnMs))
    setCamiones((actual) => ({ ...actual, [p.placa]: p }))
  })

  const cargarPedidos = () =>
    api
      .pedidos(ESTADOS_EN_MAPA)
      .then(setPedidos)
      .catch(() => {})
  useAlRecibir('pedido', cargarPedidos)

  // Crear el mapa (una sola vez)
  useEffect(() => {
    let mapa
    let cancelado = false
    registrarPmtiles()

    mapaDisponible().then((hay) => {
      if (cancelado) return
      if (!hay) {
        setFalta(true)
        return
      }
      mapa = new maplibregl.Map({
        container: contenedor.current,
        style: estiloBase(),
        center: CENTRO_SANTO_DOMINGO,
        zoom: 13,
        minZoom: 10,
        maxZoom: 18,
      })
      mapa.addControl(new maplibregl.NavigationControl(), 'top-right')
      mapa.addControl(new maplibregl.ScaleControl({ unit: 'metric' }))
      mapa.on('load', () => dibujarZonas(mapa))
      mapaRef.current = mapa
      setListo(true)

      // Lo conocido hasta ahora; lo nuevo llega por WebSocket
      api
        .posiciones()
        .then((lista) =>
          setCamiones((actual) => {
            const copia = { ...actual }
            lista.forEach((p) => {
              if (!copia[p.placa]) copia[p.placa] = p
            })
            return copia
          }),
        )
        .catch(() => {})
      cargarPedidos()
    })

    const marcadoresActuales = marcadores.current
    const pinesActuales = pines.current
    return () => {
      cancelado = true
      marcadoresActuales.forEach((m) => m.remove())
      marcadoresActuales.clear()
      pinesActuales.forEach((m) => m.remove())
      pinesActuales.clear()
      mapaRef.current = null
      if (mapa) mapa.remove()
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  // Reloj para saber qué camiones dejaron de reportar
  useEffect(() => {
    const id = setInterval(() => setAhora(Date.now()), 1000)
    return () => clearInterval(id)
  }, [])

  // Crear o mover el marcador de cada camión
  useEffect(() => {
    const mapa = mapaRef.current
    if (!listo || !mapa) return
    Object.values(camiones).forEach((p) => {
      let marcador = marcadores.current.get(p.placa)
      if (!marcador) {
        marcador = new maplibregl.Marker({ element: crearElementoCamion(p) }).setLngLat([p.lon, p.lat]).addTo(mapa)
        marcadores.current.set(p.placa, marcador)
      } else {
        marcador.setLngLat([p.lon, p.lat])
      }
      const elemento = marcador.getElement()
      elemento.classList.toggle('marcador-sin-senal', ahora - p.recibidoEnMs > SIN_SENAL_MS)
      elemento.classList.toggle('marcador-celular', p.origen === 'celular')
    })
  }, [camiones, ahora, listo])

  // Pines de los clientes con pedidos activos
  useEffect(() => {
    const mapa = mapaRef.current
    if (!listo || !mapa) return
    const visibles = new Set()
    pedidos
      .filter((p) => p.lat != null && p.lon != null)
      .forEach((p) => {
        visibles.add(p.id)
        let pin = pines.current.get(p.id)
        if (!pin) {
          pin = new maplibregl.Marker({ element: crearElementoCliente(p), anchor: 'bottom' })
            .setLngLat([p.lon, p.lat])
            .addTo(mapa)
          pines.current.set(p.id, pin)
        }
        pin.getElement().title = `#${p.id} · ${p.cliente} · ${p.estado}`
        pin.getElement().classList.toggle('pin-en-camino', p.estado === 'EN_CAMINO')
      })
    pines.current.forEach((pin, id) => {
      if (!visibles.has(id)) {
        pin.remove()
        pines.current.delete(id)
      }
    })
  }, [pedidos, listo])

  const centrarEn = (p) => mapaRef.current?.flyTo({ center: [p.lon, p.lat], zoom: 16 })

  if (falta) {
    return (
      <div className="mapa-faltante">
        <h2>Falta el mapa de Santo Domingo</h2>
        <p>Genéralo una sola vez (con internet) desde la carpeta <code>mapa</code>:</p>
        <pre>powershell -ExecutionPolicy Bypass -File .\generar-mapa.ps1</pre>
        <p>Después recarga esta página. A partir de ahí funciona sin internet.</p>
      </div>
    )
  }

  const lista = Object.values(camiones).sort((a, b) => a.placa.localeCompare(b.placa))
  const enVivo = lista.filter((p) => ahora - p.recibidoEnMs <= SIN_SENAL_MS).length
  const conUbicacion = pedidos.filter((p) => p.lat != null).length

  return (
    <div className="mapa-envoltura">
      <div ref={contenedor} className="mapa" />
      <aside className="panel-flota">
        <div className="flota-cabecera">
          <span className={`punto-vivo ${conexion === 'conectado' ? 'vivo' : ''}`} />
          <strong>
            {enVivo} {enVivo === 1 ? 'camión' : 'camiones'} en vivo
          </strong>
        </div>
        <p className="texto-suave">
          {conexion === 'conectado' ? 'WebSocket conectado' : 'Reconectando WebSocket...'}
          {retrasoMs !== null && conexion === 'conectado' && ` · retraso ${retrasoMs} ms`}
        </p>
        <p className="texto-suave">
          {conUbicacion} {conUbicacion === 1 ? 'pedido activo' : 'pedidos activos'} en el mapa
        </p>
        {lista.length === 0 && (
          <p className="texto-suave flota-vacia">
            Sin camiones todavía. Ejecuta el simulador:
            <code>java simulador/SimuladorGps.java</code>
          </p>
        )}
        {lista.map((p) => {
          const segundos = Math.max(0, Math.round((ahora - p.recibidoEnMs) / 1000))
          const sinSenal = ahora - p.recibidoEnMs > SIN_SENAL_MS
          return (
            <button key={p.placa} className="fila-camion" onClick={() => centrarEn(p)}>
              <span className={`icono-camion ${sinSenal ? 'apagado' : ''}`}>
                <SvgCamion />
              </span>
              <span className="info-camion">
                <strong>{p.placa}</strong>
                <span className="texto-suave">
                  {p.origen === 'celular' ? 'Celular' : 'GPS'} · {Math.round(p.velocidadKmh)} km/h
                </span>
              </span>
              <span className={`texto-suave ${sinSenal ? 'sin-senal' : ''}`}>
                {sinSenal ? 'sin señal' : `hace ${segundos} s`}
              </span>
            </button>
          )
        })}
      </aside>
    </div>
  )
}

/** Polígonos de las zonas guardados en PostGIS, con su color y nombre. */
function dibujarZonas(mapa) {
  api
    .zonas()
    .then((geojson) => {
      if (!geojson || !mapa.getStyle()) return
      mapa.addSource('zonas', { type: 'geojson', data: geojson })
      mapa.addLayer({
        id: 'zonas-relleno',
        type: 'fill',
        source: 'zonas',
        paint: { 'fill-color': ['get', 'color'], 'fill-opacity': 0.08 },
      })
      mapa.addLayer({
        id: 'zonas-borde',
        type: 'line',
        source: 'zonas',
        paint: { 'line-color': ['get', 'color'], 'line-width': 2, 'line-dasharray': [3, 2] },
      })
      mapa.addLayer({
        id: 'zonas-nombre',
        type: 'symbol',
        source: 'zonas',
        layout: {
          'text-field': ['concat', 'ZONA ', ['upcase', ['get', 'nombre']]],
          'text-font': ['Noto Sans Regular'],
          'text-size': 15,
          'text-letter-spacing': 0.1,
        },
        paint: { 'text-color': ['get', 'color'], 'text-halo-color': '#fff', 'text-halo-width': 2 },
      })
    })
    .catch(() => {})
}

function crearElementoCamion(p) {
  const el = document.createElement('div')
  el.className = 'marcador-camion'
  el.innerHTML = `<svg width="22" height="22" viewBox="0 0 24 24" aria-hidden="true">
      <path d="M2 6h12v9H2z M14 9h4l3 4v2h-7z" fill="#fff"/>
      <circle cx="6" cy="17" r="2" fill="#fff"/><circle cx="17" cy="17" r="2" fill="#fff"/></svg>`
  const etiqueta = document.createElement('span')
  etiqueta.textContent = p.placa
  el.appendChild(etiqueta)
  return el
}

function crearElementoCliente(p) {
  const el = document.createElement('div')
  el.className = 'pin-cliente'
  el.innerHTML = `<svg width="28" height="36" viewBox="0 0 34 44" aria-hidden="true">
      <path d="M17 43 C17 43 2 26 2 16 A15 15 0 0 1 32 16 C32 26 17 43 17 43 Z" fill="currentColor" stroke="#fff" stroke-width="2.5"/>
      <circle cx="17" cy="16" r="6" fill="#fff"/></svg>`
  const etiqueta = document.createElement('span')
  etiqueta.textContent = `#${p.id}`
  el.appendChild(etiqueta)
  return el
}

function SvgCamion() {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" aria-hidden="true">
      <path d="M2 6h12v9H2z M14 9h4l3 4v2h-7z" fill="currentColor" />
      <circle cx="6" cy="17" r="2" fill="currentColor" />
      <circle cx="17" cy="17" r="2" fill="currentColor" />
    </svg>
  )
}
