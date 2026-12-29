package ec.pediruta.despacho;

import ec.pediruta.comun.NegocioException;
import ec.pediruta.comun.ReintentoOptimista;
import ec.pediruta.remoto.PedidoRemoto;
import ec.pediruta.remoto.PedidosRpc;
import ec.pediruta.remoto.ServicioNoDisponibleException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Cada 5 segundos:
 * 1. Vence las ofertas que pasaron sus 60 s sin respuesta (el pedido pasa a otro chofer).
 * 2. Revisa la cola de pedidos sin chofer por si se liberó algún camión.
 *
 * Si justo en ese momento el chofer pulsa "Aceptar", las dos operaciones chocan;
 * @Version en Despacho garantiza que solo una gana.
 */
@Slf4j
@Component
public class VigilanteOfertas {

    private final DespachoService despacho;
    private final ReintentoOptimista reintento;
    private final PedidosRpc rpc;

    public VigilanteOfertas(DespachoService despacho, ReintentoOptimista reintento, PedidosRpc rpc) {
        this.despacho = despacho;
        this.reintento = reintento;
        this.rpc = rpc;
    }

    /**
     * Conciliación: cada 15 s le pregunta a Pedidos qué está listo o en camino y se pone al
     * día. Es la red de seguridad por si un mensaje o la respuesta de un RPC se perdieron.
     */
    @Scheduled(fixedDelay = 15000, initialDelay = 8000)
    public void conciliar() {
        List<PedidoRemoto> remotos;
        try {
            remotos = rpc.paraDespacho();
        } catch (ServicioNoDisponibleException e) {
            return; // ya quedó en el log; se intenta en la próxima vuelta
        }
        for (PedidoRemoto pedido : remotos) {
            try {
                reintento.ejecutar(() -> {
                    despacho.recibir(pedido);
                    return null;
                });
            } catch (RuntimeException e) {
                log.warn("No se pudo conciliar el pedido #{}: {}", pedido.id(), e.getMessage());
            }
        }
    }

    @Scheduled(fixedDelay = 5000, initialDelay = 10000)
    public void revisar() {
        for (Long id : despacho.ofertasVencidas()) {
            try {
                reintento.ejecutar(() -> despacho.expirar(id));
            } catch (NegocioException e) {
                log.debug("Oferta {} ya respondida: {}", id, e.getMessage());
            } catch (RuntimeException e) {
                log.warn("No se pudo vencer la oferta {}: {}", id, e.getMessage());
            }
        }
        try {
            reintento.ejecutar(() -> {
                despacho.revisarCola();
                return null;
            });
        } catch (RuntimeException e) {
            log.warn("No se pudo revisar la cola de pedidos: {}", e.getMessage());
        }
    }
}
