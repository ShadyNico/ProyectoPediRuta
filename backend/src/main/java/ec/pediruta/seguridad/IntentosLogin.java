package ec.pediruta.seguridad;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Freno contra quien intenta adivinar contraseñas (fuerza bruta):
 * después de N fallos seguidos, ese usuario queda bloqueado unos minutos.
 *
 * Se guarda en memoria (ConcurrentHashMap, seguro con varios hilos). Con réplicas
 * (Sprint 7) cada réplica tendría su propio contador; para compartirlo se movería a Redis.
 */
@Component
public class IntentosLogin {

    private final int maximo;
    private final Duration bloqueo;
    private final Clock reloj;
    private final Map<String, Registro> registros = new ConcurrentHashMap<>();

    @Autowired
    public IntentosLogin(@Value("${pediruta.seguridad.intentos-maximos:5}") int maximo,
                         @Value("${pediruta.seguridad.minutos-bloqueo:5}") long minutosBloqueo) {
        this(maximo, Duration.ofMinutes(minutosBloqueo), Clock.systemUTC());
    }

    IntentosLogin(int maximo, Duration bloqueo, Clock reloj) {
        this.maximo = maximo;
        this.bloqueo = bloqueo;
        this.reloj = reloj;
    }

    /** Lanza 429 si el usuario está bloqueado ahora mismo. */
    public void verificar(String usuario) {
        Registro r = registros.get(clave(usuario));
        if (r != null && r.bloqueadoHasta() != null) {
            long restantes = Duration.between(reloj.instant(), r.bloqueadoHasta()).toSeconds();
            if (restantes > 0) {
                throw new DemasiadosIntentosException(restantes);
            }
            registros.remove(clave(usuario)); // ya pasó el castigo: empieza de cero
        }
    }

    /** Suma un fallo. Devuelve true si con este fallo el usuario quedó bloqueado. */
    public boolean fallo(String usuario) {
        Registro nuevo = registros.compute(clave(usuario), (k, actual) -> {
            int fallos = (actual == null ? 0 : actual.fallos()) + 1;
            Instant hasta = fallos >= maximo ? reloj.instant().plus(bloqueo) : null;
            return new Registro(fallos, hasta);
        });
        return nuevo.bloqueadoHasta() != null;
    }

    /** Ingreso correcto: se olvidan los fallos anteriores. */
    public void exito(String usuario) {
        registros.remove(clave(usuario));
    }

    int fallos(String usuario) {
        Registro r = registros.get(clave(usuario));
        return r == null ? 0 : r.fallos();
    }

    private static String clave(String usuario) {
        return usuario == null ? "" : usuario.trim().toLowerCase();
    }

    private record Registro(int fallos, Instant bloqueadoHasta) {
    }
}
