package ec.pediruta.seguridad;

import ec.pediruta.comun.NegocioException;
import org.springframework.http.HttpStatus;

/** 403: el usuario está identificado, pero no tiene permiso para esto. */
public class AccesoDenegadoException extends NegocioException {

    public AccesoDenegadoException(String mensaje) {
        super(HttpStatus.FORBIDDEN, mensaje);
    }
}
