package ec.pediruta.comun;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Le pone a cada petición un código de traza (traceId) y lo devuelve en el encabezado
 * X-Trace-Id y dentro de los errores. Si un usuario reporta "me salió un error con el
 * código a1b2c3d4e5f6", se busca ese código en los logs y aparece todo lo que pasó.
 *
 * En sistemas distribuidos (Sprint 5) el mismo código viajará de un servicio a otro.
 * Va primero (HIGHEST_PRECEDENCE) para que hasta los errores 401/403 lo lleven.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class FiltroTraza extends OncePerRequestFilter {

    public static final String ENCABEZADO = "X-Trace-Id";
    public static final String CLAVE = "traceId";
    private static final Pattern VALIDO = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta, FilterChain cadena)
            throws ServletException, IOException {
        String traza = traerOCrear(peticion.getHeader(ENCABEZADO));
        MDC.put(CLAVE, traza);
        respuesta.setHeader(ENCABEZADO, traza);
        long inicio = System.nanoTime();
        try {
            cadena.doFilter(peticion, respuesta);
        } finally {
            registrar(peticion, respuesta.getStatus(), (System.nanoTime() - inicio) / 1_000_000);
            MDC.remove(CLAVE);
            MDC.remove("usuario");
        }
    }

    /** Se acepta el código que manda otro servicio; si no trae uno válido, se crea. */
    static String traerOCrear(String recibido) {
        if (recibido != null && VALIDO.matcher(recibido).matches()) {
            return recibido;
        }
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private static void registrar(HttpServletRequest peticion, int estado, long ms) {
        String ruta = peticion.getRequestURI(); // sin la query: nunca se escribe ?access_token= en el log
        if (!ruta.startsWith("/api/") && !ruta.startsWith("/ws/") && !ruta.startsWith("/interno/")) {
            return;
        }
        if (ruta.equals("/api/salud") || ruta.startsWith("/interno/pedidos/para-") || ruta.equals("/interno/posiciones")) {
            log.debug("{} {} -> {} ({} ms)", peticion.getMethod(), ruta, estado, ms); // cada 10 s: no ensuciar
        } else if (estado >= 500) {
            log.error("{} {} -> {} ({} ms)", peticion.getMethod(), ruta, estado, ms);
        } else if (estado >= 400) {
            log.warn("{} {} -> {} ({} ms)", peticion.getMethod(), ruta, estado, ms);
        } else {
            log.info("{} {} -> {} ({} ms)", peticion.getMethod(), ruta, estado, ms);
        }
    }
}
