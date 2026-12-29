package ec.pediruta.seguridad;

import ec.pediruta.comun.Auditoria;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Slf4j
@Service
public class AuthService {

    private final UsuarioRepository usuarios;
    private final PasswordEncoder claves;
    private final ServicioJwt jwt;
    private final IntentosLogin intentos;

    /**
     * Hash de una clave cualquiera. Si el usuario no existe, igual se compara contra él:
     * así la respuesta tarda lo mismo y nadie puede adivinar usuarios midiendo el tiempo.
     */
    private final String hashFalso;

    public AuthService(UsuarioRepository usuarios, PasswordEncoder claves, ServicioJwt jwt, IntentosLogin intentos) {
        this.usuarios = usuarios;
        this.claves = claves;
        this.jwt = jwt;
        this.intentos = intentos;
        this.hashFalso = claves.encode("usuario-que-no-existe");
    }

    @Transactional(readOnly = true)
    public RespuestaLogin login(String nombreUsuario, String clave) {
        String usuario = nombreUsuario == null ? "" : nombreUsuario.trim().toLowerCase();
        try {
            intentos.verificar(usuario);
        } catch (DemasiadosIntentosException e) {
            Auditoria.registrar("LOGIN_BLOQUEADO", "usuario=" + usuario);
            throw e;
        }

        Usuario encontrado = usuarios.findByUsuarioIgnoreCase(usuario).orElse(null);
        boolean claveCorrecta = claves.matches(clave == null ? "" : clave,
                encontrado == null ? hashFalso : encontrado.getClaveHash());

        if (encontrado == null || !claveCorrecta || !encontrado.isActivo()) {
            boolean bloqueado = intentos.fallo(usuario);
            Auditoria.registrar(bloqueado ? "LOGIN_BLOQUEADO" : "LOGIN_FALLIDO", "usuario=" + usuario);
            throw new CredencialesInvalidasException();
        }

        intentos.exito(usuario);
        ServicioJwt.TokenEmitido token = jwt.emitir(encontrado);
        Auditoria.registrar("LOGIN_OK", "usuario=" + usuario + " rol=" + encontrado.getRol());
        return new RespuestaLogin(token.token(), token.expiraEn(), new Perfil(encontrado.getUsuario(),
                encontrado.getNombre(), encontrado.getRol(), encontrado.getPlaca()));
    }

    public record Perfil(String usuario, String nombre, Rol rol, String placa) {

        static Perfil de(UsuarioSesion sesion) {
            return new Perfil(sesion.usuario(), sesion.nombre(), sesion.rol(), sesion.placa());
        }
    }

    public record RespuestaLogin(String token, Instant expiraEn, Perfil usuario) {
    }
}
