package ec.pediruta.seguridad;

import org.springframework.security.core.context.SecurityContextHolder;

/** Atajos para que los controladores sepan quién está llamando. */
public final class Sesion {

    private Sesion() {
    }

    public static UsuarioSesion actual() {
        UsuarioSesion sesion = UsuarioSesion.de(SecurityContextHolder.getContext().getAuthentication());
        if (sesion == null) {
            throw new AccesoDenegadoException("Inicia sesión para continuar");
        }
        return sesion;
    }
}
