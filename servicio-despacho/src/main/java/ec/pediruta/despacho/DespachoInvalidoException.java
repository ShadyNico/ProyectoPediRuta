package ec.pediruta.despacho;

import ec.pediruta.comun.NegocioException;
import org.springframework.http.HttpStatus;

public class DespachoInvalidoException extends NegocioException {

    public DespachoInvalidoException(String mensaje) {
        super(HttpStatus.CONFLICT, mensaje);
    }
}
