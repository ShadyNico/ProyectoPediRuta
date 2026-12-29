package ec.pediruta.despacho;

public enum EstadoCamion {
    /** Disponible para recibir un pedido. */
    LIBRE,
    /** Se le ofreció un pedido y el chofer está decidiendo (máximo 60 s). */
    OFERTA,
    /** Va a entregar un pedido. */
    EN_RUTA
}
