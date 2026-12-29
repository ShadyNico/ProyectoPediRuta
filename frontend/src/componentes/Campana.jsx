import { useEffect, useRef, useState } from 'react'
import { api, hora } from '../api.js'
import { useAlRecibir } from '../tiemporeal.js'

// Sprint 5: avisos del servicio de Notificaciones (puerto 8082).
// Si ese servicio está apagado, la campana se ve gris y lo demás sigue funcionando.
const INTERVALO_MS = 15000

export default function Campana() {
  const [bandeja, setBandeja] = useState({ sinLeer: 0, avisos: [] })
  const [disponible, setDisponible] = useState(true)
  const [abierta, setAbierta] = useState(false)
  const caja = useRef(null)

  const cargar = async () => {
    try {
      setBandeja(await api.notificaciones())
      setDisponible(true)
    } catch {
      setDisponible(false)
    }
  }

  useEffect(() => {
    cargar()
    const id = setInterval(cargar, INTERVALO_MS)
    return () => clearInterval(id)
  }, [])

  // El aviso pasa por la cola y tarda un poco más que el WebSocket: por eso se espera
  useAlRecibir('pedido', cargar, 1500)
  useAlRecibir('despacho', cargar, 1500)

  useEffect(() => {
    if (!abierta) return undefined
    const cerrar = (e) => {
      if (!caja.current?.contains(e.target)) setAbierta(false)
    }
    document.addEventListener('mousedown', cerrar)
    return () => document.removeEventListener('mousedown', cerrar)
  }, [abierta])

  const alternar = async () => {
    const abrir = !abierta
    setAbierta(abrir)
    if (abrir && bandeja.sinLeer > 0) {
      try {
        await api.marcarLeidas()
        setBandeja((b) => ({ ...b, sinLeer: 0 }))
      } catch {
        setDisponible(false)
      }
    }
  }

  return (
    <div className="campana" ref={caja}>
      <button
        className={`boton-campana ${disponible ? '' : 'campana-apagada'}`}
        onClick={alternar}
        aria-label={`Avisos, ${bandeja.sinLeer} sin leer`}
      >
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
          <path d="M6 9a6 6 0 1 1 12 0c0 6 2 7 2 7H4s2-1 2-7M10 20a2 2 0 0 0 4 0" strokeLinecap="round" strokeLinejoin="round" />
        </svg>
        {bandeja.sinLeer > 0 && <span className="contador-avisos">{Math.min(99, bandeja.sinLeer)}</span>}
      </button>
      {abierta && (
        <div className="lista-avisos">
          <strong>Avisos</strong>
          {!disponible && <p className="texto-suave">El servicio de avisos no responde. Llegarán cuando vuelva.</p>}
          {disponible && bandeja.avisos.length === 0 && <p className="texto-suave">Todavía no tienes avisos.</p>}
          {bandeja.avisos.map((a) => (
            <div key={a.id} className={`aviso-item ${a.leida ? '' : 'aviso-nuevo'}`}>
              <div>
                <strong>{a.titulo}</strong>
                <span>{hora(a.creadaEn)}</span>
              </div>
              <p>{a.texto}</p>
            </div>
          ))}
        </div>
      )}
    </div>
  )
}
