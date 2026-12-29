import { useEffect, useRef, useState } from 'react'
import { enviar, useAlRecibir, useEventos } from '../tiemporeal.js'
import { api, dinero, guardarLocal, leerLocal } from '../api.js'
import { sesionActual } from '../sesion.js'
import MapaRuta from './MapaRuta.jsx'

// Vista del chofer (pensada para el celular):
// - Sprint 2: comparte su ubicación GPS por WebSocket.
// - Sprint 3: entra en turno, recibe ofertas con 60 s para aceptar y marca la entrega.
// - Sprint 4: el chofer ve SOLO su camión (la placa viene de su usuario). El administrador
//   puede elegir cualquier camión para dar soporte.
const MINIMO_ENTRE_ENVIOS_MS = 3000

export default function VistaChofer() {
  const usuario = sesionActual()?.usuario
  const esChofer = usuario?.rol === 'CHOFER'
  const [camiones, setCamiones] = useState([])
  const [placa, setPlaca] = useState(() => (esChofer ? usuario.placa : leerLocal('pediruta.placa', 'PBA-1234')))
  const [despacho, setDespacho] = useState(null)
  const [ocupado, setOcupado] = useState(false)
  const [error, setError] = useState(null)
  const ultimaOferta = useRef(null)

  const camion = camiones.find((c) => c.placa === placa)

  const cargarCamiones = () =>
    api
      .camiones()
      .then(setCamiones)
      .catch((e) => setError(e.message))

  const cargarDespacho = async () => {
    try {
      const actual = await api.despachoDe(placa)
      setDespacho(actual)
      // Nueva oferta: vibra el celular (si el navegador lo permite)
      if (actual?.estado === 'OFRECIDO' && ultimaOferta.current !== actual.id) {
        ultimaOferta.current = actual.id
        navigator.vibrate?.([300, 150, 300])
      }
    } catch (e) {
      setError(e.message)
    }
  }

  useEffect(() => {
    cargarCamiones()
  }, [])

  useEffect(() => {
    if (!esChofer) guardarLocal('pediruta.placa', placa)
    setDespacho(null)
    cargarDespacho()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [placa])

  // Respaldo del Sprint 5: si la cola o el WebSocket fallan, igual se consulta cada 10 s
  useEffect(() => {
    const id = setInterval(cargarDespacho, 10000)
    return () => clearInterval(id)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [placa])

  // Cualquier cambio de ofertas llega por WebSocket; se vuelve a consultar la del camión
  useAlRecibir('despacho', () => {
    cargarDespacho()
    cargarCamiones()
  })

  const accion = async (funcion) => {
    setOcupado(true)
    setError(null)
    try {
      await funcion()
      await Promise.all([cargarDespacho(), cargarCamiones()])
    } catch (e) {
      setError(e.message)
      await cargarDespacho()
    } finally {
      setOcupado(false)
    }
  }

  return (
    <div className="vista-chofer">
      <div className="columna-chofer">
        <section className="tarjeta-chofer">
          <h2>Mi camión</h2>
          {esChofer ? (
            <div className="placa-fija">
              <span className="texto-suave">Placa</span>
              <strong>{placa}</strong>
            </div>
          ) : (
            <label className="campo">
              <span>Placa (como administración puedes elegir cualquier camión)</span>
              <select value={placa} onChange={(e) => setPlaca(e.target.value)} disabled={ocupado}>
                {camiones.length === 0 && <option value={placa}>{placa}</option>}
                {camiones.map((c) => (
                  <option key={c.placa} value={c.placa}>
                    {c.placa} · {c.chofer}
                  </option>
                ))}
              </select>
            </label>
          )}
          {camion && (
            <div className="resumen-camion">
              <span>
                <strong>{camion.chofer}</strong> · Zona {camion.zona} · hasta {Number(camion.capacidadKg)} kg
              </span>
              <button
                className={`interruptor ${camion.enTurno ? 'encendido' : ''}`}
                disabled={ocupado}
                onClick={() => accion(() => api.turno(placa, !camion.enTurno))}
              >
                <span className="perilla" />
                {camion.enTurno ? 'En turno' : 'Fuera de turno'}
              </button>
            </div>
          )}
          {error && <div className="aviso aviso-error">{error}</div>}
        </section>

        <PedidoActual despacho={despacho} camion={camion} ocupado={ocupado} accion={accion} placa={placa} />

        <CompartirUbicacion placa={placa} />
      </div>
    </div>
  )
}

function PedidoActual({ despacho, camion, ocupado, accion, placa }) {
  const [ahora, setAhora] = useState(Date.now())
  useEffect(() => {
    const id = setInterval(() => setAhora(Date.now()), 500)
    return () => clearInterval(id)
  }, [])

  if (!despacho) {
    return (
      <section className="tarjeta-chofer">
        <h2>Pedido</h2>
        <p className="texto-suave">
          {camion?.enTurno
            ? 'Sin pedidos por ahora. Cuando la bodega termine uno de tu zona, te llegará aquí.'
            : 'Entra en turno para recibir pedidos.'}
        </p>
      </section>
    )
  }

  const conUbicacion = despacho.lat != null && despacho.lon != null
  const detalle = (
    <>
      <div className="fila-total">
        <h3>Pedido #{despacho.pedidoId}</h3>
        {despacho.zona && <span className="insignia insignia-preparando">Zona {despacho.zona}</span>}
      </div>
      <p className="cliente-entrega">
        <strong>{despacho.cliente}</strong>
        <span className="texto-suave">{despacho.direccion}</span>
      </p>
      <ul className="lista-entrega">
        {despacho.items.map((i) => (
          <li key={i.productoId}>
            <span>{i.nombre}</span>
            <strong>x {i.cantidad}</strong>
          </li>
        ))}
      </ul>
      <div className="fila-total">
        <span>
          {Number(despacho.pesoKg)} kg · {despacho.items.length} {despacho.items.length === 1 ? 'producto' : 'productos'}
        </span>
        <strong>{dinero(despacho.total)}</strong>
      </div>
    </>
  )

  if (despacho.estado === 'OFRECIDO') {
    const total = new Date(despacho.expiraEn) - new Date(despacho.ofrecidoEn)
    const restante = Math.max(0, new Date(despacho.expiraEn) - ahora)
    const segundos = Math.ceil(restante / 1000)
    return (
      <section className="tarjeta-chofer tarjeta-oferta">
        <h2>¡Nuevo pedido para ti!</h2>
        <Cuenta segundos={segundos} fraccion={total > 0 ? restante / total : 0} />
        {detalle}
        {conUbicacion && <MapaRuta placa={placa} despachoId={despacho.id} />}
        <div className="acciones-oferta">
          <button
            className="boton boton-secundario"
            disabled={ocupado || segundos === 0}
            onClick={() => accion(() => api.rechazar(despacho.id, placa))}
          >
            Rechazar
          </button>
          <button
            className="boton boton-exito"
            disabled={ocupado || segundos === 0}
            onClick={() => accion(() => api.aceptar(despacho.id, placa))}
          >
            Aceptar
          </button>
        </div>
        <p className="texto-suave centrado">
          {segundos === 0 ? 'Tiempo agotado: el pedido pasa a otro chofer.' : 'Si no respondes, el pedido pasa a otro chofer.'}
        </p>
      </section>
    )
  }

  return (
    <section className="tarjeta-chofer">
      <h2>Entrega en curso</h2>
      {detalle}
      {conUbicacion && <MapaRuta placa={placa} despachoId={despacho.id} />}
      <button
        className="boton boton-exito"
        disabled={ocupado}
        onClick={() => accion(() => api.entregar(despacho.id, placa))}
      >
        Marcar entregado
      </button>
    </section>
  )
}

function Cuenta({ segundos, fraccion }) {
  const radio = 48
  const circunferencia = 2 * Math.PI * radio
  return (
    <div className="cuenta-regresiva">
      <svg width="116" height="116" viewBox="0 0 116 116" aria-hidden="true">
        <circle cx="58" cy="58" r={radio} stroke="#E1E5EA" strokeWidth="9" fill="none" />
        <circle
          cx="58"
          cy="58"
          r={radio}
          stroke={segundos <= 10 ? '#D64545' : '#F28C28'}
          strokeWidth="9"
          fill="none"
          strokeLinecap="round"
          strokeDasharray={circunferencia}
          strokeDashoffset={circunferencia * (1 - fraccion)}
          transform="rotate(-90 58 58)"
        />
      </svg>
      <div className="cuenta-texto">
        <strong className={segundos <= 10 ? 'urgente' : ''}>{segundos} s</strong>
        <span>para aceptar</span>
      </div>
    </div>
  )
}

// Sprint 2: compartir el GPS del navegador por WebSocket
function CompartirUbicacion({ placa }) {
  const [compartiendo, setCompartiendo] = useState(false)
  const [ultima, setUltima] = useState(null)
  const [enviados, setEnviados] = useState(0)
  const [error, setError] = useState(null)
  const vigilancia = useRef(null)
  const ultimoEnvio = useRef(0)

  const conexion = useEventos((m) => {
    if (m.tipo === 'error') setError(m.datos.mensaje)
  })

  const detener = () => {
    if (vigilancia.current !== null) navigator.geolocation.clearWatch(vigilancia.current)
    vigilancia.current = null
    setCompartiendo(false)
  }

  useEffect(() => detener, []) // al salir de la pantalla, deja de usar el GPS
  useEffect(() => detener(), [placa]) // si cambia de camión, se detiene

  const iniciar = () => {
    setError(null)
    if (!window.isSecureContext) {
      setError('El navegador solo permite el GPS en https o en localhost.')
      return
    }
    if (!('geolocation' in navigator)) {
      setError('Este navegador no tiene GPS.')
      return
    }
    setCompartiendo(true)
    vigilancia.current = navigator.geolocation.watchPosition(
      (pos) => {
        const ahora = Date.now()
        if (ahora - ultimoEnvio.current < MINIMO_ENTRE_ENVIOS_MS) return
        ultimoEnvio.current = ahora
        const datos = {
          tipo: 'posicion',
          placa,
          lat: pos.coords.latitude,
          lon: pos.coords.longitude,
          velocidad: Math.max(0, (pos.coords.speed ?? 0) * 3.6),
          enviadoEnMs: ahora,
        }
        setUltima({ ...datos, precision: Math.round(pos.coords.accuracy) })
        if (enviar(datos)) setEnviados((n) => n + 1)
      },
      (e) => {
        setError(e.code === e.PERMISSION_DENIED ? 'Debes permitir el acceso a la ubicación.' : e.message)
        detener()
      },
      { enableHighAccuracy: true, maximumAge: 2000, timeout: 20000 },
    )
  }

  return (
    <section className="tarjeta-chofer">
      <h2>Mi ubicación</h2>
      <div className={`estado-gps ${compartiendo ? 'estado-gps-activo' : ''}`}>
        <span className="punto-vivo vivo" />
        <div>
          <strong>{compartiendo ? 'Compartiendo ubicación' : 'Ubicación apagada'}</strong>
          <span className="texto-suave">
            {conexion === 'conectado' ? 'Conectado al servidor' : 'Sin conexión al servidor, reintentando...'}
          </span>
        </div>
      </div>
      {ultima && (
        <div className="datos-gps">
          <span>
            Lat {ultima.lat.toFixed(5)} · Lon {ultima.lon.toFixed(5)}
          </span>
          <span>
            Precisión ±{ultima.precision} m · {Math.round(ultima.velocidad)} km/h · {enviados} enviadas
          </span>
        </div>
      )}
      {error && <div className="aviso aviso-error">{error}</div>}
      {compartiendo ? (
        <button className="boton boton-secundario" onClick={detener}>
          Dejar de compartir
        </button>
      ) : (
        <button className="boton boton-primario" onClick={iniciar}>
          Empezar a compartir
        </button>
      )}
      <p className="texto-suave">
        Si usas el simulador GPS, no hace falta: el camión {placa} ya envía su posición.
      </p>
    </section>
  )
}
