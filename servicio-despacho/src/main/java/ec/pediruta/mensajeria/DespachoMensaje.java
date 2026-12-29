package ec.pediruta.mensajeria;

import ec.pediruta.comun.FiltroTraza;
import ec.pediruta.despacho.DespachoDto;
import org.slf4j.MDC;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Lo que este servicio cuenta a los demás.
 *
 * @param tipo     OFRECIDO, ACEPTADO, RECHAZADO, EXPIRADO, ENTREGADO o SIN_CHOFER
 * @param despacho la oferta; null cuando el tipo es SIN_CHOFER
 */
public record DespachoMensaje(String eventoId, String traza, OffsetDateTime ocurridoEn,
                              String tipo, Long pedidoId, DespachoDto despacho) {

    public static DespachoMensaje de(DespachoDto d) {
        return nuevo(d.estado().name(), d.pedidoId(), d);
    }

    public static DespachoMensaje sinChofer(Long pedidoId) {
        return nuevo("SIN_CHOFER", pedidoId, null);
    }

    private static DespachoMensaje nuevo(String tipo, Long pedidoId, DespachoDto d) {
        return new DespachoMensaje(UUID.randomUUID().toString(), MDC.get(FiltroTraza.CLAVE),
                OffsetDateTime.now(), tipo, pedidoId, d);
    }

    public String ruta() {
        return "despacho." + tipo.toLowerCase();
    }
}
