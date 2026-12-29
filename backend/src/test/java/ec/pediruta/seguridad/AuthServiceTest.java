package ec.pediruta.seguridad;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuthServiceTest {

    private final BCryptPasswordEncoder claves = new BCryptPasswordEncoder(4); // 4 rondas: rápido en pruebas
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private AuthService auth;

    @BeforeEach
    void preparar() {
        ConfiguracionSeguridad config = new ConfiguracionSeguridad(new ObjectMapper(),
                "clave-de-prueba-con-mas-de-32-caracteres-ok");
        ServicioJwt jwt = new ServicioJwt(config.emisorJwt(), Duration.ofHours(8), Clock.systemUTC());
        auth = new AuthService(usuarios, claves, jwt, new IntentosLogin(5, Duration.ofMinutes(5), Clock.systemUTC()));

        Usuario bodega = new Usuario("bodega", claves.encode("bodega123"), "Bodega Central", Rol.BODEGA, null);
        when(usuarios.findByUsuarioIgnoreCase(anyString())).thenReturn(Optional.empty());
        when(usuarios.findByUsuarioIgnoreCase("bodega")).thenReturn(Optional.of(bodega));
    }

    @Test
    void conClaveCorrectaEntregaTokenYPerfil() {
        AuthService.RespuestaLogin r = auth.login("  Bodega ", "bodega123");

        assertThat(r.token()).isNotBlank();
        assertThat(r.usuario().rol()).isEqualTo(Rol.BODEGA);
        assertThat(r.usuario().nombre()).isEqualTo("Bodega Central");
    }

    @Test
    void conClaveIncorrectaResponde401() {
        assertThatThrownBy(() -> auth.login("bodega", "otra"))
                .isInstanceOf(CredencialesInvalidasException.class)
                .hasMessage("Usuario o contraseña incorrectos");
    }

    @Test
    void unUsuarioInexistenteRecibeElMismoMensaje() {
        // Mismo texto que la clave incorrecta: así no se puede averiguar qué usuarios existen
        assertThatThrownBy(() -> auth.login("noexiste", "bodega123"))
                .isInstanceOf(CredencialesInvalidasException.class)
                .hasMessage("Usuario o contraseña incorrectos");
    }

    @Test
    void despuesDeCincoFallosNiLaClaveCorrectaEntra() {
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> auth.login("bodega", "adivinando"))
                    .isInstanceOf(CredencialesInvalidasException.class);
        }
        assertThatThrownBy(() -> auth.login("bodega", "bodega123"))
                .isInstanceOf(DemasiadosIntentosException.class);
    }
}
