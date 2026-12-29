package ec.pediruta.rutas;

import ec.pediruta.comun.NegocioException;
import org.springframework.http.HttpStatus;

/** 400: el punto está fuera de las calles conocidas. */
public class RutaNoDisponibleException extends NegocioException {

    public RutaNoDisponibleException(String mensaje) {
        super(HttpStatus.BAD_REQUEST, mensaje);
    }
}
