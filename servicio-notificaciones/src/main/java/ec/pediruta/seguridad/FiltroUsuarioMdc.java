package ec.pediruta.seguridad;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Pone el usuario de la petición en el MDC de los logs, así cada línea dice
 * quién hizo qué. Lo limpia FiltroTraza al terminar la petición.
 */
class FiltroUsuarioMdc extends OncePerRequestFilter {

    static final String CLAVE = "usuario";

    @Override
    protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta, FilterChain cadena)
            throws ServletException, IOException {
        Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
        UsuarioSesion sesion = autenticacion == null ? null : UsuarioSesion.de(autenticacion);
        if (sesion != null) {
            MDC.put(CLAVE, sesion.usuario());
        }
        cadena.doFilter(peticion, respuesta);
    }
}
