package ec.pediruta.despacho;

/**
 * OFRECIDO ──► ACEPTADO ──► ENTREGADO
 *    ├──► RECHAZADO  (el chofer dijo que no)
 *    └──► EXPIRADO   (no respondió en 60 s)
 */
public enum EstadoDespacho {
    OFRECIDO,
    ACEPTADO,
    RECHAZADO,
    EXPIRADO,
    ENTREGADO
}
