import { useState } from 'react'
import { api } from '../api.js'
import { iniciarSesion } from '../sesion.js'
import IndicadorSalud from './IndicadorSalud.jsx'

// Usuarios de demostración (los crea DatosUsuarios.java la primera vez).
// Se muestran para la presentación; en producción no aparecerían.
const DEMO = [
  { usuario: 'tienda', clave: 'cliente123', rol: 'Cliente', nombre: 'Tienda La Esquina' },
  { usuario: 'despensa', clave: 'cliente123', rol: 'Cliente', nombre: 'Despensa El Ahorro' },
  { usuario: 'bodega', clave: 'bodega123', rol: 'Bodega', nombre: 'Bodega Central' },
  { usuario: 'ana', clave: 'chofer123', rol: 'Chofer', nombre: 'Ana Toapanta · PBC-5678' },
  { usuario: 'juan', clave: 'chofer123', rol: 'Chofer', nombre: 'Juan Pérez · PBA-1234' },
  { usuario: 'admin', clave: 'admin123', rol: 'Administración', nombre: 'Ve todo' },
]

export default function Login({ aviso }) {
  const [usuario, setUsuario] = useState('')
  const [clave, setClave] = useState('')
  const [verClave, setVerClave] = useState(false)
  const [enviando, setEnviando] = useState(false)
  const [error, setError] = useState(null)

  const ingresar = async (e) => {
    e?.preventDefault()
    setEnviando(true)
    setError(null)
    try {
      iniciarSesion(await api.login(usuario.trim(), clave))
    } catch (err) {
      setError(err.message)
      setClave('')
    } finally {
      setEnviando(false)
    }
  }

  const usarDemo = (d) => {
    setUsuario(d.usuario)
    setClave(d.clave)
    setError(null)
  }

  return (
    <div className="login">
      <section className="login-marca">
        <div className="login-logo">
          <IconoRuta />
          <span>PediRuta</span>
        </div>
        <h1>Pedidos y despachos para distribuidoras de Santo Domingo</h1>
        <p>Inventario, bodega, choferes y mapa en tiempo real, en un solo lugar. Funciona sin internet.</p>
        <div className="login-salud">
          <IndicadorSalud />
        </div>
      </section>

      <section className="login-panel">
        <form className="login-formulario" onSubmit={ingresar}>
          <div>
            <h2>Ingresar</h2>
            <p className="texto-suave">Usa tu usuario y contraseña</p>
          </div>

          {aviso && <div className="aviso aviso-alerta">{aviso}</div>}

          <label className="campo">
            <span>Usuario</span>
            <input
              value={usuario}
              onChange={(e) => setUsuario(e.target.value)}
              autoComplete="username"
              autoFocus
              placeholder="Ej.: bodega"
            />
          </label>
          <label className="campo">
            <span>Contraseña</span>
            <div className="campo-clave">
              <input
                type={verClave ? 'text' : 'password'}
                value={clave}
                onChange={(e) => setClave(e.target.value)}
                autoComplete="current-password"
              />
              <button type="button" className="boton-ver" onClick={() => setVerClave((v) => !v)}>
                {verClave ? 'Ocultar' : 'Ver'}
              </button>
            </div>
          </label>

          {error && <div className="aviso aviso-error">{error}</div>}

          <button className="boton boton-primario" disabled={enviando || !usuario.trim() || !clave}>
            {enviando ? 'Ingresando...' : 'Ingresar'}
          </button>
        </form>

        <div className="login-demo">
          <p className="texto-suave">Usuarios de prueba (toca uno para llenar el formulario):</p>
          <div className="lista-demo">
            {DEMO.map((d) => (
              <button key={d.usuario} type="button" className="usuario-demo" onClick={() => usarDemo(d)}>
                <strong>{d.usuario}</strong>
                <span>
                  {d.rol} · {d.nombre}
                </span>
              </button>
            ))}
          </div>
        </div>
      </section>
    </div>
  )
}

function IconoRuta() {
  return (
    <svg width="34" height="34" viewBox="0 0 48 48" fill="none" aria-hidden="true">
      <circle cx="12" cy="36" r="5" stroke="#fff" strokeWidth="3" />
      <path d="M36 6c-5 0-9 4-9 9 0 7 9 15 9 15s9-8 9-15c0-5-4-9-9-9z" fill="#F28C28" />
      <circle cx="36" cy="15" r="3" fill="#fff" />
      <path d="M17 36h10a7 7 0 0 0 0-14h-6" stroke="#fff" strokeWidth="3" strokeLinecap="round" strokeDasharray="1 5" />
    </svg>
  )
}
