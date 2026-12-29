import { useEffect, useRef, useState } from 'react'
import maplibregl from 'maplibre-gl'
import 'maplibre-gl/dist/maplibre-gl.css'
import { CENTRO_SANTO_DOMINGO, estiloBase, mapaDisponible, registrarPmtiles } from './mapaBase.js'
import { api, duracion, kilometros } from '../api.js'

// Sprint 6, investigación: los tres algoritmos en el mismo viaje.
// Los puntos de color son los cruces que cada uno tuvo que revisar para encontrar la ruta.
const COLOR = { Dijkstra: '#D64545', 'A*': '#3B6FB6', 'A* mejorado': '#2F9E5B' }
const EJEMPLO = { desde: { lat: -0.256, lon: -79.168 }, hasta: { lat: -0.287, lon: -79.195 } }
const PASOS = 45 // cuadros de la animación

export default function VistaRutas() {
  const contenedor = useRef(null)
  const mapaRef = useRef(null)
  const pines = useRef({})
  const animacion = useRef(null)
  const elegir = useRef(null)
  const [listo, setListo] = useState(false)
  const [sinMapa, setSinMapa] = useState(false)
  const [puntos, setPuntos] = useState(EJEMPLO)
  const [resultado, setResultado] = useState(null)
  const [visible, setVisible] = useState('Dijkstra')
  const [cargando, setCargando] = useState(false)
  const [error, setError] = useState(null)

  // Primer toque: salida. Segundo toque: llegada. Tercero: vuelve a empezar.
  elegir.current = (p) =>
    setPuntos((actual) => (actual.desde && !actual.hasta ? { desde: actual.desde, hasta: p } : { desde: p, hasta: null }))

  useEffect(() => {
    let mapa
    let cancelado = false
    registrarPmtiles()
    mapaDisponible().then((hay) => {
      if (cancelado) return
      if (!hay) {
        setSinMapa(true)
        return
      }
      mapa = new maplibregl.Map({
        container: contenedor.current,
        style: estiloBase(),
        center: CENTRO_SANTO_DOMINGO,
        zoom: 12.3,
      })
      mapa.addControl(new maplibregl.NavigationControl({ showCompass: false }), 'top-right')
      mapa.on('click', (e) => elegir.current({ lat: e.lngLat.lat, lon: e.lngLat.lng }))
      mapa.on('load', () => {
        const vacio = { type: 'FeatureCollection', features: [] }
        mapa.addSource('vistos', { type: 'geojson', data: vacio })
        mapa.addLayer({
          id: 'vistos',
          type: 'circle',
          source: 'vistos',
          paint: { 'circle-radius': 3, 'circle-color': COLOR.Dijkstra, 'circle-opacity': 0.55 },
        })
        mapa.addSource('ruta', { type: 'geojson', data: vacio })
        mapa.addLayer({
          id: 'ruta',
          type: 'line',
          source: 'ruta',
          layout: { 'line-cap': 'round', 'line-join': 'round' },
          paint: { 'line-color': '#F28C28', 'line-width': 6 },
        })
        mapaRef.current = mapa
        setListo(true)
      })
    })
    return () => {
      cancelado = true
      cancelAnimationFrame(animacion.current)
      mapaRef.current = null
      if (mapa) mapa.remove()
    }
  }, [])

  // Pines de salida y llegada
  useEffect(() => {
    const mapa = mapaRef.current
    if (!listo || !mapa) return
    Object.entries({ desde: '#1E3A5F', hasta: '#D64545' }).forEach(([cual, color]) => {
      pines.current[cual]?.remove()
      const p = puntos[cual]
      pines.current[cual] = p ? new maplibregl.Marker({ color }).setLngLat([p.lon, p.lat]).addTo(mapa) : null
    })
  }, [puntos, listo])

  useEffect(() => {
    setResultado(null)
    if (!puntos.desde || !puntos.hasta) return undefined
    let vigente = true
    setCargando(true)
    setError(null)
    api
      .compararRutas(puntos.desde, puntos.hasta)
      .then((r) => vigente && setResultado(r))
      .catch((e) => vigente && setError(e.message))
      .finally(() => vigente && setCargando(false))
    return () => {
      vigente = false
    }
  }, [puntos])

  // Dibuja la ruta y anima cómo avanzó la búsqueda del algoritmo elegido
  useEffect(() => {
    const mapa = mapaRef.current
    if (!listo || !mapa) return undefined
    cancelAnimationFrame(animacion.current)
    const vistos = resultado?.algoritmos.find((a) => a.algoritmo === visible)?.vistos ?? []
    mapa.getSource('ruta').setData({
      type: 'Feature',
      properties: {},
      geometry: { type: 'LineString', coordinates: resultado?.ruta.linea ?? [] },
    })
    mapa.setPaintProperty('vistos', 'circle-color', COLOR[visible])
    const pintar = (n) =>
      mapa.getSource('vistos').setData({
        type: 'Feature',
        properties: {},
        geometry: { type: 'MultiPoint', coordinates: vistos.slice(0, n) },
      })
    const quieto = window.matchMedia('(prefers-reduced-motion: reduce)').matches
    let paso = quieto ? PASOS : 0
    const avanzar = () => {
      paso = Math.min(PASOS, paso + 1)
      pintar(Math.ceil((vistos.length * paso) / PASOS))
      if (paso < PASOS) animacion.current = requestAnimationFrame(avanzar)
    }
    avanzar()
    return () => cancelAnimationFrame(animacion.current)
  }, [resultado, visible, listo])

  const base = resultado?.algoritmos[0].revisados
  return (
    <div className="vista-rutas">
      <div className="mapa-rutas">
        <div ref={contenedor} className="mapa" />
      </div>
      <aside className="panel-lateral">
        <div>
          <h2>Comparar algoritmos</h2>
          <p className="texto-suave">
            {puntos.desde && !puntos.hasta
              ? 'Ahora toca el mapa donde termina el viaje.'
              : 'Toca el mapa para elegir otra salida y después la llegada.'}
          </p>
        </div>
        {sinMapa && <div className="aviso aviso-error">Falta el mapa de Santo Domingo.</div>}
        {error && <div className="aviso aviso-error">{error}</div>}
        {cargando && <p className="texto-suave">Calculando...</p>}
        {resultado && (
          <>
            <div className="fila-total fila-total-grande">
              <span>Ruta más rápida</span>
              <strong>
                {duracion(resultado.ruta.segundos)} · {kilometros(resultado.ruta.metros)}
              </strong>
            </div>
            <p className="texto-suave">Los tres llegan a la misma ruta. Toca uno para ver qué cruces revisó.</p>
            {resultado.algoritmos.map((a) => (
              <button
                key={a.algoritmo}
                className={`algoritmo ${visible === a.algoritmo ? 'algoritmo-activo' : ''}`}
                aria-pressed={visible === a.algoritmo}
                onClick={() => setVisible(a.algoritmo)}
              >
                <span className="algoritmo-nombre">
                  <span className="punto" style={{ background: COLOR[a.algoritmo] }} />
                  <strong>{a.algoritmo}</strong>
                  <span>{a.algoritmo === 'Dijkstra' ? 'referencia' : comparado(a.revisados, base)}</span>
                </span>
                <span className="algoritmo-barra">
                  <span style={{ width: `${(100 * a.revisados) / resultado.crucesDelMapa}%`, background: COLOR[a.algoritmo] }} />
                </span>
                <span className="algoritmo-datos">
                  <span>{a.revisados.toLocaleString('es-EC')} cruces revisados</span>
                  <span>{(a.microseg / 1000).toFixed(2).replace('.', ',')} ms</span>
                </span>
              </button>
            ))}
            <p className="texto-suave">
              La barra muestra qué parte de los {resultado.crucesDelMapa.toLocaleString('es-EC')} cruces del mapa se revisó.
              Un solo viaje es un ejemplo: el resultado de la investigación está en el experimento con 1000 viajes.
            </p>
          </>
        )}
      </aside>
    </div>
  )
}

function comparado(revisados, base) {
  const diferencia = Math.round(100 * (1 - revisados / base))
  return diferencia >= 0 ? `${diferencia} % menos` : `${-diferencia} % más`
}
