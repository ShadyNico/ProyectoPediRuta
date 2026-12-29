package ec.pediruta.tiemporeal;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.pediruta.mensajeria.DespachoCambiado;
import ec.pediruta.pedidos.PedidoCambiado;
import ec.pediruta.seguridad.UsuarioSesion;
import ec.pediruta.tracking.PosicionRecibida;
import ec.pediruta.tracking.ProtocoloGps;
import ec.pediruta.tracking.TrackingService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tema 1.4 – WebSockets.
 *
 * Un solo canal bidireccional para todo el sistema:
 * - El servidor ENVÍA a todos los navegadores conectados:
 *     {"tipo":"posicion","datos":{...}}  cuando un camión se mueve
 *     {"tipo":"pedido","datos":{...}}    cuando un pedido se crea o cambia
 * - El navegador del chofer ENVÍA su ubicación:
 *     {"tipo":"posicion","placa":"PBA-1234","lat":-0.25,"lon":-79.17,"velocidad":30}
 *
 * Patrón Observer: este canal escucha los eventos internos (PosicionRecibida,
 * PedidoCambiado) sin que TrackingService ni PedidoService sepan que existe.
 *
 * Sprint 4: solo entra quien trae un token válido (?access_token=...). Cada mensaje
 * se reparte según el rol (ver Destinatarios), y un chofer solo puede enviar la
 * ubicación de su propio camión. Si el token vence, se cierra la conexión (código 4401).
 */
@Slf4j
@Component
public class CanalEventos extends TextWebSocketHandler {

    private static final int TIEMPO_ENVIO_MS = 5000;
    private static final int BUFFER_BYTES = 256 * 1024;

    /** Código de cierre propio (rango 4000-4999): "tu token venció, vuelve a iniciar sesión". */
    static final CloseStatus TOKEN_VENCIDO = new CloseStatus(4401, "token vencido");

    private final Map<String, Conexion> sesiones = new ConcurrentHashMap<>();
    private final ObjectMapper json;
    private final TrackingService tracking;

    public CanalEventos(ObjectMapper json, TrackingService tracking) {
        this.json = json;
        this.tracking = tracking;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession sesion) throws Exception {
        UsuarioSesion usuario = UsuarioSesion.de(sesion.getPrincipal());
        if (usuario == null) { // no debería pasar: Spring Security ya exige el token en /ws
            sesion.close(CloseStatus.POLICY_VIOLATION);
            return;
        }
        // El decorador permite enviar desde varios hilos a la vez sin mezclar mensajes,
        // y descarta a un cliente demasiado lento en lugar de frenar a todos.
        WebSocketSession segura = new ConcurrentWebSocketSessionDecorator(sesion, TIEMPO_ENVIO_MS, BUFFER_BYTES);
        sesiones.put(sesion.getId(), new Conexion(segura, usuario));
        log.info("{} ({}) conectado por WebSocket ({} conectados)", usuario.usuario(), usuario.rol(), sesiones.size());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession sesion, CloseStatus estado) {
        Conexion conexion = sesiones.remove(sesion.getId());
        if (conexion != null) {
            log.info("{} desconectado ({} conectados)", conexion.usuario().usuario(), sesiones.size());
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession sesion, TextMessage mensaje) {
        try {
            JsonNode nodo = json.readTree(mensaje.getPayload());
            if ("posicion".equals(nodo.path("tipo").asText())) {
                Conexion conexion = sesiones.get(sesion.getId());
                String placa = nodo.path("placa").asText();
                if (conexion == null || !conexion.usuario().puedeOperar(placa)) {
                    enviarA(sesion, "error", Map.of("mensaje", "Solo puedes enviar la ubicación de tu propio camión"));
                    return;
                }
                Long enviado = nodo.hasNonNull("enviadoEnMs") ? nodo.get("enviadoEnMs").asLong() : null;
                tracking.registrar(ProtocoloGps.crear(
                        nodo.path("placa").asText(),
                        nodo.path("lat").asDouble(Double.NaN),
                        nodo.path("lon").asDouble(Double.NaN),
                        nodo.path("velocidad").asDouble(0),
                        enviado,
                        "celular"));
            }
        } catch (JsonProcessingException | IllegalArgumentException e) {
            enviarA(sesion, "error", Map.of("mensaje", e.getMessage()));
        }
    }

    @EventListener
    public void alRecibirPosicion(PosicionRecibida evento) {
        publicar("posicion", evento.posicion());
    }

    /** Se ejecuta después del commit: nunca se avisa de un pedido que luego se deshizo. */
    @TransactionalEventListener(fallbackExecution = true)
    public void alCambiarPedido(PedidoCambiado evento) {
        publicar("pedido", evento.pedido());
    }

    /** Ofertas y entregas: solo le llegan al chofer de esa placa (y a bodega/administración). */
    @EventListener // ya viene confirmado por el servicio de Despacho
    public void alCambiarDespacho(DespachoCambiado evento) {
        publicar("despacho", evento.despacho());
    }

    /**
     * Envía el evento a cada conectado según su rol. Cada tipo de mensaje se convierte
     * a JSON una sola vez aunque haya cien navegadores conectados.
     */
    public void publicar(String tipo, Object datos) {
        Map<String, TextMessage> armados = new HashMap<>();
        Instant ahora = Instant.now();
        sesiones.forEach((id, conexion) -> {
            if (conexion.vencida(ahora)) {
                cerrar(id, conexion);
                return;
            }
            String tipoFinal = Destinatarios.tipoPara(conexion.usuario(), tipo, datos);
            if (tipoFinal == null) {
                return;
            }
            TextMessage mensaje = armados.computeIfAbsent(tipoFinal,
                    t -> armar(t, t.equals(tipo) ? datos : Map.of()));
            if (mensaje != null) {
                enviar(conexion.sesion(), mensaje);
            }
        });
    }

    private void cerrar(String id, Conexion conexion) {
        sesiones.remove(id);
        try {
            conexion.sesion().close(TOKEN_VENCIDO);
        } catch (Exception e) {
            log.debug("No se pudo cerrar la sesión {}: {}", id, e.getMessage());
        }
    }

    public int conectados() {
        return sesiones.size();
    }

    private void enviarA(WebSocketSession sesion, String tipo, Object datos) {
        TextMessage mensaje = armar(tipo, datos);
        Conexion conexion = sesiones.get(sesion.getId());
        WebSocketSession segura = conexion == null ? sesion : conexion.sesion();
        if (mensaje != null) {
            enviar(segura, mensaje);
        }
    }

    private TextMessage armar(String tipo, Object datos) {
        try {
            return new TextMessage(json.writeValueAsString(Map.of("tipo", tipo, "datos", datos)));
        } catch (JsonProcessingException e) {
            log.error("No se pudo convertir el evento {} a JSON", tipo, e);
            return null;
        }
    }

    private void enviar(WebSocketSession sesion, TextMessage mensaje) {
        try {
            if (sesion.isOpen()) {
                sesion.sendMessage(mensaje);
            }
        } catch (Exception e) {
            // La red no es confiable: si un navegador falla, los demás siguen recibiendo
            log.debug("No se pudo enviar a la sesión {}: {}", sesion.getId(), e.getMessage());
        }
    }

    private record Conexion(WebSocketSession sesion, UsuarioSesion usuario) {

        boolean vencida(Instant ahora) {
            return usuario.expira() != null && ahora.isAfter(usuario.expira());
        }
    }
}
