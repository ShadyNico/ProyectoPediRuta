package ec.pediruta.mensajeria;

/** Aviso del servicio de Pedidos: solo los campos que hacen falta para redactar el mensaje. */
public record PedidoMensaje(String eventoId, String traza, Pedido pedido) {

    public record Pedido(Long id, String cliente, String estado, String zona,
                         String placaAsignada, String choferAsignado, String creadoPor) {
    }
}
