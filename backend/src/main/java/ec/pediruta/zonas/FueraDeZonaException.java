package ec.pediruta.zonas;

import ec.pediruta.comun.NegocioException;
import org.springframework.http.HttpStatus;

public class FueraDeZonaException extends NegocioException {

    public FueraDeZonaException() {
        super(HttpStatus.BAD_REQUEST, "Esa ubicación está fuera del área de reparto de Santo Domingo");
    }
}
