package ec.pediruta.mensajeria;

import ec.pediruta.comun.FiltroTraza;
import ec.pediruta.comun.ReintentoOptimista;
import ec.pediruta.pedidos.PedidoService;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * Escucha lo que decide el servicio de Despacho y actualiza lo que ve la bodega.
 * Recibir el mismo mensaje dos veces deja el pedido igual (idempotente).
 */
@Slf4j
@Component
public class OyenteDespachos {

    private final PedidoService pedidos;
    private final ReintentoOptimista reintento;
    private final ApplicationEventPublisher eventos;

    public OyenteDespachos(PedidoService pedidos, ReintentoOptimista reintento, ApplicationEventPublisher eventos) {
        this.pedidos = pedidos;
        this.reintento = reintento;
        this.eventos = eventos;
    }

    @RabbitListener(queues = Topologia.PEDIDOS_DESPACHOS)
    public void alCambiarDespacho(DespachoMensaje mensaje) {
        if (mensaje.traza() != null) {
            MDC.put(FiltroTraza.CLAVE, mensaje.traza());
        }
        try {
            log.info("Despacho avisa: pedido #{} {}", mensaje.pedidoId(), mensaje.tipo());
            DespachoDto d = mensaje.despacho();
            reintento.ejecutar(() -> {
                pedidos.registrarOferta(mensaje.pedidoId(), mensaje.tipo(),
                        d == null ? null : d.placa(), d == null ? null : d.chofer());
                return null;
            });
            if (d != null) {
                eventos.publishEvent(new DespachoCambiado(d));
            }
        } finally {
            MDC.remove(FiltroTraza.CLAVE);
        }
    }
}
