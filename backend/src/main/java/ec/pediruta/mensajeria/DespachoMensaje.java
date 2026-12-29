package ec.pediruta.mensajeria;

import java.time.OffsetDateTime;

/**
 * Aviso del servicio de Despacho.
 *
 * @param tipo     OFRECIDO, ACEPTADO, RECHAZADO, EXPIRADO, ENTREGADO o SIN_CHOFER
 * @param despacho la oferta; null cuando el tipo es SIN_CHOFER
 */
public record DespachoMensaje(String eventoId, String traza, OffsetDateTime ocurridoEn,
                              String tipo, Long pedidoId, DespachoDto despacho) {
}
