package ec.pediruta.seguridad;

import ec.pediruta.comun.NegocioException;
import org.springframework.http.HttpStatus;

/** 429: demasiados intentos fallidos seguidos; frena a quien intenta adivinar claves. */
public class DemasiadosIntentosException extends NegocioException {

    private final long segundosRestantes;

    public DemasiadosIntentosException(long segundosRestantes) {
        super(HttpStatus.TOO_MANY_REQUESTS, "Demasiados intentos fallidos. Espera "
                + Math.max(1, (segundosRestantes + 59) / 60) + " minuto(s) e intenta de nuevo");
        this.segundosRestantes = segundosRestantes;
    }

    public long getSegundosRestantes() {
        return segundosRestantes;
    }
}
