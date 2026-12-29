package ec.pediruta.seguridad;

import ec.pediruta.comun.NegocioException;
import org.springframework.http.HttpStatus;

/**
 * 401 en el login. El mensaje es el mismo si falla el usuario o la clave,
 * para no revelar qué usuarios existen.
 */
public class CredencialesInvalidasException extends NegocioException {

    public CredencialesInvalidasException() {
        super(HttpStatus.UNAUTHORIZED, "Usuario o contraseña incorrectos");
    }
}
