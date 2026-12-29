package ec.pediruta.mensajeria;

/** Evento interno: llegó un aviso de Despacho; el WebSocket lo pasa al chofer y a la bodega. */
public record DespachoCambiado(DespachoDto despacho) {
}
