package ec.pediruta.mensajeria;

import ec.pediruta.comun.FiltroTraza;
import ec.pediruta.comun.ReintentoOptimista;
import ec.pediruta.despacho.DespachoService;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Cuando la bodega marca un pedido LISTO, llega aquí por la cola y se le busca chofer.
 * Si este servicio estaba apagado, el mensaje lo esperó en RabbitMQ.
 */
@Slf4j
@Component
public class OyentePedidos {

    private final DespachoService despacho;
    private final ReintentoOptimista reintento;

    public OyentePedidos(DespachoService despacho, ReintentoOptimista reintento) {
        this.despacho = despacho;
        this.reintento = reintento;
    }

    @RabbitListener(queues = Topologia.DESPACHO_PEDIDOS)
    public void alQuedarListo(PedidoMensaje mensaje) {
        if (mensaje.traza() != null) {
            MDC.put(FiltroTraza.CLAVE, mensaje.traza());
        }
        try {
            log.info("Llegó por la cola el pedido #{}", mensaje.pedido().id());
            reintento.ejecutar(() -> {
                despacho.recibir(mensaje.pedido());
                return null;
            });
        } finally {
            MDC.remove(FiltroTraza.CLAVE);
        }
    }
}
