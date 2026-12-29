package ec.pediruta.seguridad;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.security.Principal;
import java.time.Instant;

/**
 * Quién hace la petición, leído del token (no de la base: así es rápido y
 * funciona igual en cualquier réplica del backend).
 */
public record UsuarioSesion(String usuario, String nombre, Rol rol, String placa, Instant expira) {

    /** Devuelve null si la petición no trae un token válido. */
    public static UsuarioSesion de(Principal principal) {
        if (!(principal instanceof JwtAuthenticationToken token)) {
            return null;
        }
        Jwt jwt = token.getToken();
        String rol = jwt.getClaimAsString("rol");
        if (rol == null) {
            return null;
        }
        return new UsuarioSesion(jwt.getSubject(), jwt.getClaimAsString("nombre"),
                Rol.valueOf(rol), jwt.getClaimAsString("placa"), jwt.getExpiresAt());
    }

    public static UsuarioSesion de(Authentication autenticacion) {
        return de((Principal) autenticacion);
    }

    public boolean es(Rol otro) {
        return rol == otro;
    }

    /** ¿Puede operar el camión con esta placa? El administrador puede operar cualquiera. */
    public boolean puedeOperar(String otraPlaca) {
        if (rol == Rol.ADMIN) {
            return true;
        }
        return rol == Rol.CHOFER && placa != null && otraPlaca != null
                && placa.equalsIgnoreCase(otraPlaca.trim());
    }
}
