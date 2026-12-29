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

    /** Los clientes solo ven lo suyo: devuelve su usuario, o null si puede ver todo. */
    public static String soloDelCliente() {
        UsuarioSesion sesion = actual();
        return sesion.es(Rol.CLIENTE) ? sesion.usuario() : null;
    }
}
