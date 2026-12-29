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

    /**
     * Un chofer solo puede tocar su propio camión. Sin esta regla, cualquier chofer
     * podría aceptar pedidos a nombre de otro cambiando la placa en la petición.
     */
    public static UsuarioSesion exigirCamionPropio(String placa) {
        UsuarioSesion sesion = actual();
        if (!sesion.puedeOperar(placa)) {
            throw new AccesoDenegadoException("Solo puedes operar tu propio camión ("
                    + (sesion.placa() == null ? "sin camión asignado" : sesion.placa()) + ")");
        }
        return sesion;
    }
}
