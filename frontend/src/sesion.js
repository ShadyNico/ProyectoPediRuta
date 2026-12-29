// Sesión del usuario (Sprint 4).
// Se guarda en sessionStorage: cada pestaña del navegador tiene su propia sesión,
// así se puede probar con la Bodega en una pestaña y un Chofer en otra.
// El token también vive en memoria por si el navegador no deja guardar nada.

const CLAVE = 'pediruta.sesion'
const oyentes = new Set()
let actual = leerGuardada()

function leerGuardada() {
  try {
    const guardada = JSON.parse(sessionStorage.getItem(CLAVE) || 'null')
    if (guardada?.token && new Date(guardada.expiraEn) > new Date()) return guardada
  } catch {
    /* sin almacenamiento: se empieza sin sesión */
  }
  return null
}

function guardar(valor) {
  try {
    if (valor) sessionStorage.setItem(CLAVE, JSON.stringify(valor))
    else sessionStorage.removeItem(CLAVE)
  } catch {
    /* no pasa nada: queda solo en memoria */
  }
}

/** { token, expiraEn, usuario: { usuario, nombre, rol, placa } } o null */
export function sesionActual() {
  if (actual && new Date(actual.expiraEn) <= new Date()) {
    cerrarSesion('Tu sesión venció. Vuelve a ingresar.')
  }
  return actual
}

export function token() {
  return sesionActual()?.token ?? null
}

export function iniciarSesion(respuestaLogin) {
  actual = respuestaLogin
  guardar(actual)
  oyentes.forEach((f) => f(null))
}

/** @param motivo texto que verá el usuario en la pantalla de ingreso (o null) */
export function cerrarSesion(motivo = null) {
  if (!actual) return
  actual = null
  guardar(null)
  oyentes.forEach((f) => f(motivo))
}

export function alCambiarSesion(funcion) {
  oyentes.add(funcion)
  return () => oyentes.delete(funcion)
}

export const NOMBRE_ROL = {
  ADMIN: 'Administración',
  BODEGA: 'Bodega',
  CHOFER: 'Chofer',
  CLIENTE: 'Cliente',
}
