package ec.pediruta.mensajeria;

import ec.pediruta.remoto.PedidoRemoto;

/** Aviso del servicio de Pedidos (los campos que no se usan se ignoran). */
public record PedidoMensaje(String eventoId, String traza, PedidoRemoto pedido) {
}
