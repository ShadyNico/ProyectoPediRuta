package ec.pediruta.comun;

import org.springframework.http.HttpStatus;

/**
 * Se lanza cuando, tras varios reintentos, otra petición sigue modificando
 * el mismo dato al mismo tiempo (bloqueo optimista con @Version).
 */
public class ConflictoConcurrenciaException extends NegocioException {

    public ConflictoConcurrenciaException() {
        super(HttpStatus.CONFLICT,
                "Otra operación cambió este despacho al mismo tiempo. Intenta de nuevo.");
    }
}
