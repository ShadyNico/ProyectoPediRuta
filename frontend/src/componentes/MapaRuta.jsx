import { useEffect, useRef, useState } from 'react'
import maplibregl from 'maplibre-gl'
import 'maplibre-gl/dist/maplibre-gl.css'
import { estiloBase, mapaDisponible, registrarPmtiles } from './mapaBase.js'
import { api, duracion, kilometros } from '../api.js'

// Sprint 6: el camino del camión al cliente, por las calles reales y sin internet.
const INTERVALO_MS = 15000

export default function MapaRuta({ placa, despachoId }) {
  const contenedor = useRef(null)
  const mapaRef = useRef(null)
  const marcas = useRef([])
  const encuadrado = useRef(false)
  const [listo, setListo] = useState(false)
  const [ruta, setRuta] = useState(null)
  const [error, setError] = useState(null)

  useEffect(() => {
    let vigente = true
    const cargar = () =>
      api
        .rutaDe(placa)
        .then((r) => {
          if (!vigente) return
          setRuta(r)
          setError(null)
        })
        .catch((e) => vigente && setError(e.message))
    cargar()
    const id = setInterval(cargar, INTERVALO_MS) // el camión se mueve: se vuelve a calcular
    return () => {
      vigente = false
      clearInterval(id)
    }
  }, [placa, despachoId])

  useEffect(() => {
    let mapa
    let cancelado = false
    registrarPmtiles()
    mapaDisponible().then((hay) => {
      if (cancelado || !hay) return
      mapa = new maplibregl.Map({
        container: contenedor.current,
        style: estiloBase(),
        center: [-79.172, -0.253],
        zoom: 13,
        attributionControl: false,
      })
      mapa.on('load', () => {
        mapa.addSource('ruta', { type: 'geojson', data: { type: 'FeatureCollection', features: [] } })
        mapa.addLayer({
          id: 'ruta',
          type: 'line',
          source: 'ruta',
          layout: { 'line-cap': 'round', 'line-join': 'round' },
          paint: { 'line-color': '#F28C28', 'line-width': 6, 'line-opacity': 0.9 },
        })
        mapaRef.current = mapa
        setListo(true)
      })
    })
    return () => {
      cancelado = true
      mapaRef.current = null
      if (mapa) mapa.remove()
    }
  }, [])

  useEffect(() => {
    const mapa = mapaRef.current
    if (!listo || !mapa || !ruta) return
    mapa.getSource('ruta').setData({
      type: 'Feature',
      properties: {},
      geometry: { type: 'LineString', coordinates: ruta.linea },
    })
    marcas.current.forEach((m) => m.remove())
    marcas.current = [
      new maplibregl.Marker({ color: '#1E3A5F' }).setLngLat(ruta.linea[0]).addTo(mapa),
      new maplibregl.Marker({ color: '#D64545' }).setLngLat(ruta.linea[ruta.linea.length - 1]).addTo(mapa),
    ]
    if (!encuadrado.current) {
      const limites = ruta.linea.reduce((l, p) => l.extend(p), new maplibregl.LngLatBounds(ruta.linea[0], ruta.linea[0]))
      mapa.fitBounds(limites, { padding: 40, maxZoom: 16, duration: 0 })
      encuadrado.current = true
    }
  }, [ruta, listo])

  return (
    <div className="ruta-chofer">
      <div className="fila-total">
        <span>Camino al cliente</span>
        {ruta && (
          <strong>
            {duracion(ruta.segundos)} · {kilometros(ruta.metros)}
          </strong>
        )}
      </div>
      <div ref={contenedor} className="mini-mapa" />
      {ruta && ruta.calles.length > 0 && (
        <p className="texto-suave">
          Por{' '}
          {[...ruta.calles]
            .filter((c) => c.nombre !== 'Calle sin nombre')
            .sort((a, b) => b.metros - a.metros)
            .slice(0, 3)
            .map((c) => c.nombre)
            .join(', ') || 'calles sin nombre'}
        </p>
      )}
      {error && <p className="texto-suave">{error}</p>}
    </div>
  )
}
