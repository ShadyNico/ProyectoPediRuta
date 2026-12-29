package ec.pediruta.seguridad;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    /** {"usuario":"ana","clave":"chofer123"} → {token, expiraEn, usuario:{...}} */
    @PostMapping("/login")
    public AuthService.RespuestaLogin login(@Valid @RequestBody Credenciales credenciales) {
        return auth.login(credenciales.usuario(), credenciales.clave());
    }

    /** Quién soy según mi token (el frontend lo usa para comprobar que sigue válido). */
    @GetMapping("/yo")
    public AuthService.Perfil yo() {
        return AuthService.Perfil.de(Sesion.actual());
    }

    public record Credenciales(
            @NotBlank(message = "escribe tu usuario") @Size(max = 40) String usuario,
            @NotBlank(message = "escribe tu contraseña") @Size(max = 100) String clave) {
    }
}
