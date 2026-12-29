package ec.pediruta.pedidos;

/** En qué va la búsqueda de chofer para un pedido LISTO. */
public enum AsignacionEstado {
    /** Se ofreció a un chofer y tiene 60 s para responder. */
    ESPERANDO_CHOFER,
    /** No hay camión libre: espera en la cola hasta que se libere uno. */
    SIN_CHOFER,
    /** Un chofer aceptó y va en camino. */
    ACEPTADA
}
