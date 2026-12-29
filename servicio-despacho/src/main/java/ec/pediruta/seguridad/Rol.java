package ec.pediruta.seguridad;

/** Los cuatro tipos de usuario de PediRuta, más el que usan los servicios entre sí. */
public enum Rol {
    /** Ve y hace todo: catálogo, bodega, choferes, mapa y métricas. */
    ADMIN,
    /** Prepara pedidos, ajusta stock y mira el mapa de la flota. */
    BODEGA,
    /** Solo opera SU camión: turno, ofertas, entregas y GPS. */
    CHOFER,
    /** Tiendas: compran y ven únicamente sus propios pedidos. */
    CLIENTE,
    /** No es una persona: otro servicio llamando por RPC a /interno/** (Sprint 5). */
    SERVICIO
}
