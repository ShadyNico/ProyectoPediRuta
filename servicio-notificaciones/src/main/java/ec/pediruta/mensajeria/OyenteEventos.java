package ec.pediruta.mensajeria;

import ec.pediruta.comun.FiltroTraza;
import ec.pediruta.notificaciones.NotificacionService;
import ec.pediruta.notificaciones.Redactor;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** Escucha todo lo que pasa con pedidos y despachos y lo convierte en avisos. */
@Component
public class OyenteEventos {

    private final NotificacionService notificaciones;

    public OyenteEventos(NotificacionService notificaciones) {
        this.notificaciones = notificaciones;
    }

    @RabbitListener(queues = Topologia.NOTIFICACIONES_PEDIDOS)
    public void pedido(PedidoMensaje mensaje) {
        conTraza(mensaje.traza(), () -> notificaciones.guardar(mensaje.eventoId(), Redactor.redactar(mensaje)));
    }

    @RabbitListener(queues = Topologia.NOTIFICACIONES_DESPACHOS)
    public void despacho(DespachoMensaje mensaje) {
        conTraza(mensaje.traza(), () -> notificaciones.guardar(mensaje.eventoId(), Redactor.redactar(mensaje)));
    }

    private static void conTraza(String traza, Runnable accion) {
        if (traza != null) {
            MDC.put(FiltroTraza.CLAVE, traza);
        }
        try {
            accion.run();
        } finally {
            MDC.remove(FiltroTraza.CLAVE);
        }
    }
}
