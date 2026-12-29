package ec.pediruta.despacho;

/** Cómo va un pedido dentro del servicio de Despacho. */
public enum EstadoReparto {
    /** Recién llegado, o la última oferta no se aceptó. */
    POR_ASIGNAR,
    /** Nadie lo puede llevar ahora: espera en cola. */
    SIN_CHOFER,
    OFRECIDO,
    EN_CAMINO,
    ENTREGADO
}
