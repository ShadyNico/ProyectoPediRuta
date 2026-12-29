package ec.pediruta.remoto;

import ec.pediruta.comun.NegocioException;
import org.springframework.http.HttpStatus;

/** 503: el otro servicio no contesta. La operación se deshizo y se puede repetir. */
public class ServicioNoDisponibleException extends NegocioException {

    public ServicioNoDisponibleException() {
        super(HttpStatus.SERVICE_UNAVAILABLE,
                "El servicio de Pedidos no responde. Tu respuesta no se guardó: intenta en unos segundos");
    }
}
