package ec.pediruta.comun;

import org.springframework.http.HttpStatus;

/** 409: la operación no se puede hacer en el estado actual. */
public class OperacionInvalidaException extends NegocioException {

    public OperacionInvalidaException(String mensaje) {
        super(HttpStatus.CONFLICT, mensaje);
    }
}
