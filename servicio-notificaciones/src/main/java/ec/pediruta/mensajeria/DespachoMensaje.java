package ec.pediruta.mensajeria;

/** Aviso del servicio de Despacho; "despacho" es null cuando el tipo es SIN_CHOFER. */
public record DespachoMensaje(String eventoId, String traza, String tipo, Long pedidoId, Despacho despacho) {

    public record Despacho(String placa, String chofer, String cliente, String zona) {
    }
}
