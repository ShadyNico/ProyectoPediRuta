package ec.pediruta.mensajeria;

import ec.pediruta.comun.FiltroTraza;
import ec.pediruta.pedidos.PedidoDto;
import org.slf4j.MDC;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Lo que viaja por la cola cuando un pedido se crea o cambia de estado.
 *
 * @param eventoId único: quien lo recibe dos veces lo reconoce y no lo repite
 * @param traza    código de la petición original, para seguirla entre servicios
 */
public record PedidoMensaje(String eventoId, String traza, OffsetDateTime ocurridoEn, PedidoDto pedido) {

    public static PedidoMensaje de(PedidoDto pedido) {
        return new PedidoMensaje(UUID.randomUUID().toString(), MDC.get(FiltroTraza.CLAVE),
                OffsetDateTime.now(), pedido);
    }

    /** "pedido.pendiente", "pedido.listo", "pedido.en_camino"... */
    public String ruta() {
        return "pedido." + pedido.estado().name().toLowerCase();
    }
}
