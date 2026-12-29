// Llamadas al backend. Si algo falla, lanza un Error con el mensaje del servidor
// (que viene del ManejadorErrores de Spring: { codigo, mensaje, detalles, traza }).
//
// Sprint 4: cada petición lleva "Authorization: Bearer <token>". Si el servidor responde
// 401 (token vencido o inválido), se cierra la sesión y se vuelve a la pantalla de ingreso.
import { cerrarSesion, token } from './sesion.js'

async function pedir(url, opciones = {}) {
  const { publica = false, ...resto } = opciones
  const llave = publica ? null : token()
  let respuesta
  try {
    respuesta = await fetch(url, {
      ...resto,
      headers: {
        'Content-Type': 'application/json',
        ...(llave ? { Authorization: `Bearer ${llave}` } : {}),
        ...(resto.headers || {}),
      },
    })
  } catch {
    throw new Error('No hay conexión con el servidor')
  }
  if (respuesta.status === 500 && !respuesta.headers.get('content-type')?.includes('json')) {
    // Lo responde el proxy de Vite cuando el servicio de esa ruta está apagado
    throw new Error('Esta parte del sistema no responde en este momento. Intenta en unos segundos')
  }
  const datos = respuesta.status === 204 ? null : await respuesta.json().catch(() => null)
  if (respuesta.status === 401 && !publica) {
    cerrarSesion(datos?.mensaje || 'Tu sesión venció. Vuelve a ingresar.')
  }
  if (!respuesta.ok) {
    const detalle = datos?.detalles?.length ? ` (${datos.detalles.join('; ')})` : ''
    // En errores del servidor se muestra el código de traza para buscarlo en los logs
    const traza = respuesta.status >= 500 && datos?.traza ? ` · código ${datos.traza}` : ''
    throw new Error((datos?.mensaje || `Error ${respuesta.status}`) + detalle + traza)
  }
  return datos
}

export const api = {
  // Sprint 4: ingreso
  login: (usuario, clave) =>
    pedir('/api/auth/login', { method: 'POST', body: JSON.stringify({ usuario, clave }), publica: true }),
  yo: () => pedir('/api/auth/yo'),

  productos: () => pedir('/api/productos'),
  crearPedido: (pedido) => pedir('/api/pedidos', { method: 'POST', body: JSON.stringify(pedido) }),
  pedidos: (estados) => pedir('/api/pedidos' + (estados ? `?estado=${estados.join(',')}` : '')),
  cambiarEstado: (id, estado) =>
    pedir(`/api/pedidos/${id}/estado`, { method: 'PATCH', body: JSON.stringify({ estado }) }),

  // Sprint 6: rutas por las calles reales
  rutaDe: (placa) => pedir(`/api/camiones/${encodeURIComponent(placa)}/ruta`),
  compararRutas: (d, h) =>
    pedir(`/api/rutas/comparar?desdeLat=${d.lat}&desdeLon=${d.lon}&hastaLat=${h.lat}&hastaLon=${h.lon}`),

  // Sprint 5: avisos (servicio de Notificaciones)
  notificaciones: () => pedir('/api/notificaciones'),
  marcarLeidas: () => pedir('/api/notificaciones/leidas', { method: 'POST' }),

  // Sprint 3: zonas, flota y despacho
  zonas: () => pedir('/api/zonas'),
  posiciones: () => pedir('/api/camiones/posiciones'),
  ubicar: (lat, lon) => pedir(`/api/zonas/ubicar?lat=${lat}&lon=${lon}`),
  camiones: () => pedir('/api/camiones'),
  turno: (placa, enTurno) =>
    pedir(`/api/camiones/${encodeURIComponent(placa)}/turno`, {
      method: 'PUT',
      body: JSON.stringify({ enTurno }),
    }),
  despachoDe: (placa) => pedir(`/api/camiones/${encodeURIComponent(placa)}/despacho`), // null si no tiene
  aceptar: (id, placa) => pedir(`/api/despachos/${id}/aceptar`, { method: 'POST', body: JSON.stringify({ placa }) }),
  rechazar: (id, placa) => pedir(`/api/despachos/${id}/rechazar`, { method: 'POST', body: JSON.stringify({ placa }) }),
  entregar: (id, placa) => pedir(`/api/despachos/${id}/entregar`, { method: 'POST', body: JSON.stringify({ placa }) }),
}

export const dinero = (n) => `$ ${Number(n).toFixed(2).replace('.', ',')}`

export const duracion = (segundos) => `${Math.max(1, Math.round(segundos / 60))} min`

export const kilometros = (metros) => `${(metros / 1000).toFixed(1).replace('.', ',')} km`

export const hora = (fechaIso) =>
  new Date(fechaIso).toLocaleTimeString('es-EC', { hour: '2-digit', minute: '2-digit' })

// localStorage puede fallar (modo privado, vista previa): nunca debe romper la página
export function leerLocal(clave, porDefecto) {
  try {
    return localStorage.getItem(clave) ?? porDefecto
  } catch {
    return porDefecto
  }
}

export function guardarLocal(clave, valor) {
  try {
    localStorage.setItem(clave, valor)
  } catch {
    /* sin almacenamiento: no pasa nada */
  }
}
