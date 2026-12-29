package ec.pediruta.comun;

import org.slf4j.MDC;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Formato único de error que recibe el frontend.
 *
 * @param codigo   código HTTP (400, 401, 403, 404, 409, 429, 500...)
 * @param mensaje  texto para mostrar al usuario (nunca detalles internos ni la pila de llamadas)
 * @param detalles errores por campo, cuando la validación falla
 * @param hora     momento del error
 * @param traza    código para buscar este error en los logs (Sprint 4)
 */
public record ErrorRespuesta(int codigo, String mensaje, List<String> detalles, OffsetDateTime hora, String traza) {

    public static ErrorRespuesta de(int codigo, String mensaje) {
        return de(codigo, mensaje, List.of());
    }

    public static ErrorRespuesta de(int codigo, String mensaje, List<String> detalles) {
        return new ErrorRespuesta(codigo, mensaje, detalles, OffsetDateTime.now(), MDC.get(FiltroTraza.CLAVE));
    }
}
