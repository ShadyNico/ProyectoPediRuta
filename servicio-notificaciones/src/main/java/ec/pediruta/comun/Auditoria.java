package ec.pediruta.comun;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Registro de auditoría: QUIÉN hizo QUÉ y CUÁNDO, en logs/auditoria.log.
 * El usuario y el código de traza los agrega el formato del log (MDC), así
 * cada línea se puede cruzar con el log general y con el error que vio el usuario.
 *
 * Ejemplo: 2026-12-29T17:40:02.113-05:00 [a1b2c3d4e5f6] ana DESPACHO_ACEPTADO | despacho=7 pedido=12 placa=PBC-5678
 */
public final class Auditoria {

    private static final Logger LOG = LoggerFactory.getLogger("auditoria");

    private Auditoria() {
    }

    public static void registrar(String accion, String detalle) {
        LOG.info("{} | {}", accion, detalle);
    }
}
