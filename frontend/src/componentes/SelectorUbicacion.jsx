import { useEffect, useRef, useState } from 'react'
import maplibregl from 'maplibre-gl'
import 'maplibre-gl/dist/maplibre-gl.css'
import { CENTRO_SANTO_DOMINGO, estiloBase, mapaDisponible, registrarPmtiles } from './mapaBase.js'

// Mini mapa donde el cliente toca (o arrastra el pin) para marcar dónde recibe el pedido.
export default function SelectorUbicacion({ valor, onCambio }) {
  const contenedor = useRef(null)
  const mapaRef = useRef(null)
  const pin = useRef(null)
  const avisar = useRef(onCambio)
  avisar.current = onCambio
  const [listo, setListo] = useState(false)
  const [sinMapa, setSinMapa] = useState(false)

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
        center: valor ? [valor.lon, valor.lat] : CENTRO_SANTO_DOMINGO,
        zoom: valor ? 15 : 13,
        attributionControl: false,
      })
      mapa.addControl(new maplibregl.NavigationControl({ showCompass: false }), 'top-right')
      mapa.on('click', (e) => avisar.current({ lat: e.lngLat.lat, lon: e.lngLat.lng }))
      mapaRef.current = mapa
      setListo(true)
    })
    return () => {
      cancelado = true
      pin.current?.remove()
      pin.current = null
      mapaRef.current = null
      if (mapa) mapa.remove()
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  // Poner o mover el pin cuando cambia la ubicación elegida
  useEffect(() => {
    const mapa = mapaRef.current
    if (!listo || !mapa) return
    if (!valor) {
      pin.current?.remove()
      pin.current = null
      return
    }
    if (!pin.current) {
      pin.current = new maplibregl.Marker({ color: '#D64545', draggable: true })
        .setLngLat([valor.lon, valor.lat])
        .addTo(mapa)
      pin.current.on('dragend', () => {
        const p = pin.current.getLngLat()
        avisar.current({ lat: p.lat, lon: p.lng })
      })
    } else {
      pin.current.setLngLat([valor.lon, valor.lat])
    }
  }, [valor, listo])

  if (sinMapa) {
    return <p className="aviso aviso-error">Falta el mapa de Santo Domingo (ver pestaña Mapa).</p>
  }
  return <div ref={contenedor} className="mini-mapa" />
}
