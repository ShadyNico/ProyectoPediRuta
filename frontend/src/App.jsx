import { useEffect, useState } from 'react'
import Campana from './componentes/Campana.jsx'
import IndicadorSalud from './componentes/IndicadorSalud.jsx'
import Login from './componentes/Login.jsx'
import Mapa from './componentes/Mapa.jsx'
import VistaCliente from './componentes/VistaCliente.jsx'
import VistaBodega from './componentes/VistaBodega.jsx'
import VistaChofer from './componentes/VistaChofer.jsx'
import VistaRutas from './componentes/VistaRutas.jsx'
import { guardarLocal, leerLocal } from './api.js'
import { alCambiarSesion, cerrarSesion, NOMBRE_ROL, sesionActual } from './sesion.js'
import { desconectar } from './tiemporeal.js'

// Sprint 4: cada rol ve solo sus pantallas. El backend aplica las mismas reglas,
// así que esconder una pestaña es comodidad, no seguridad.
const VISTAS = [
  { id: 'cliente', nombre: 'Cliente', roles: ['CLIENTE', 'ADMIN'] },
  { id: 'bodega', nombre: 'Bodega', roles: ['BODEGA', 'ADMIN'] },
  { id: 'chofer', nombre: 'Chofer', roles: ['CHOFER', 'ADMIN'] },
  { id: 'mapa', nombre: 'Mapa', roles: ['BODEGA', 'ADMIN'] },
  { id: 'rutas', nombre: 'Rutas', roles: ['ADMIN'] },
]

export default function App() {
  const [sesion, setSesion] = useState(sesionActual)
  const [motivo, setMotivo] = useState(null)

  useEffect(
    () =>
      alCambiarSesion((razon) => {
        const nueva = sesionActual()
        if (!nueva) desconectar()
        setSesion(nueva)
        setMotivo(razon)
      }),
    [],
  )

  // Cierra la sesión justo cuando vence el token (8 horas)
  useEffect(() => {
    if (!sesion) return undefined
    const restante = new Date(sesion.expiraEn) - new Date()
    const id = setTimeout(() => cerrarSesion('Tu sesión venció. Vuelve a ingresar.'), Math.max(0, restante))
    return () => clearTimeout(id)
  }, [sesion])

  if (!sesion) return <Login aviso={motivo} />
  return <Principal sesion={sesion} />
}

function Principal({ sesion }) {
  const { usuario } = sesion
  const permitidas = VISTAS.filter((v) => v.roles.includes(usuario.rol))
  const claveVista = `pediruta.vista.${usuario.rol}`
  const [vista, setVista] = useState(() => {
    const guardada = leerLocal(claveVista, permitidas[0].id)
    return permitidas.some((v) => v.id === guardada) ? guardada : permitidas[0].id
  })

  const cambiarVista = (id) => {
    setVista(id)
    guardarLocal(claveVista, id)
  }

  return (
    <div className="app">
      <header className="cabecera">
        <h1>PediRuta</h1>
        {permitidas.length > 1 && (
          <nav className="pestanas">
            {permitidas.map((v) => (
              <button
                key={v.id}
                className={`pestana ${vista === v.id ? 'pestana-activa' : ''}`}
                onClick={() => cambiarVista(v.id)}
              >
                {v.nombre}
              </button>
            ))}
          </nav>
        )}
        <IndicadorSalud />
        <Campana />
        <div className="usuario-actual">
          <div className="avatar">{usuario.nombre.charAt(0)}</div>
          <div className="usuario-datos">
            <strong>{usuario.nombre}</strong>
            <span>
              {NOMBRE_ROL[usuario.rol]}
              {usuario.placa ? ` · ${usuario.placa}` : ''}
            </span>
          </div>
          <button className="boton-salir" onClick={() => cerrarSesion()}>
            Salir
          </button>
        </div>
      </header>
      <main className={`contenido ${vista === 'mapa' ? 'contenido-mapa' : ''}`}>
        {vista === 'cliente' && <VistaCliente />}
        {vista === 'bodega' && <VistaBodega />}
        {vista === 'chofer' && <VistaChofer />}
        {vista === 'mapa' && <Mapa />}
        {vista === 'rutas' && <VistaRutas />}
      </main>
    </div>
  )
}
