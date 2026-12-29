// Configuración compartida por todos los mapas (mapa principal y selector de ubicación).
import maplibregl from 'maplibre-gl'
import { Protocol } from 'pmtiles'
import { crearEstilo } from './estiloMapa.js'

export const ARCHIVO_MAPA = '/mapa/santo_domingo.pmtiles'
export const CENTRO_SANTO_DOMINGO = [-79.172, -0.253] // [longitud, latitud]

let protocoloRegistrado = false

/** Enseña a MapLibre a leer el archivo .pmtiles local. Se hace una sola vez. */
export function registrarPmtiles() {
  if (protocoloRegistrado) return
  maplibregl.addProtocol('pmtiles', new Protocol().tile)
  protocoloRegistrado = true
}

/** ¿Existe el archivo del mapa? (Vite responde index.html cuando falta) */
export async function mapaDisponible() {
  try {
    const r = await fetch(ARCHIVO_MAPA, { method: 'HEAD' })
    const tipo = r.headers.get('content-type') || ''
    return r.ok && !tipo.includes('text/html')
  } catch {
    return false
  }
}

export function estiloBase() {
  return crearEstilo(`pmtiles://${window.location.origin}${ARCHIVO_MAPA}`)
}
