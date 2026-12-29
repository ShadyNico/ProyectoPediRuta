package ec.pediruta.seguridad;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** El token se puede leer, pero no falsificar ni usar vencido. */
class ServicioJwtTest {

    private static final String SECRETO = "clave-de-prueba-con-mas-de-32-caracteres-ok";

    private final ConfiguracionSeguridad config = new ConfiguracionSeguridad(new ObjectMapper(), SECRETO);
    private final ServicioJwt jwt = new ServicioJwt(config.emisorJwt(), Duration.ofHours(8), Clock.systemUTC());
    private final JwtDecoder lector = config.lectorJwt();
    private final Usuario ana = new Usuario("Ana", "hash", "Ana Toapanta", Rol.CHOFER, "PBC-5678");

    @Test
    void elTokenLlevaUsuarioRolYPlaca() {
        ServicioJwt.TokenEmitido emitido = jwt.emitir(ana);

        Jwt leido = lector.decode(emitido.token());
        assertThat(leido.getSubject()).isEqualTo("ana");
        assertThat(leido.getClaimAsString("rol")).isEqualTo("CHOFER");
        assertThat(leido.getClaimAsString("placa")).isEqualTo("PBC-5678");
        assertThat(leido.getClaimAsString("nombre")).isEqualTo("Ana Toapanta");
        assertThat(emitido.expiraEn()).isAfter(Instant.now().plus(Duration.ofHours(7)));
    }

    @Test
    void siAlguienCambiaElRolDentroDelTokenSeRechaza() {
        String[] partes = jwt.emitir(ana).token().split("\\.");
        String datos = new String(Base64.getUrlDecoder().decode(partes[1]), StandardCharsets.UTF_8);
        String trucado = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(datos.replace("CHOFER", "ADMIN").getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> lector.decode(partes[0] + "." + trucado + "." + partes[2]))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void unTokenFirmadoConOtraClaveSeRechaza() {
        ConfiguracionSeguridad otra = new ConfiguracionSeguridad(new ObjectMapper(), SECRETO + "-distinta");
        String ajeno = new ServicioJwt(otra.emisorJwt(), Duration.ofHours(8), Clock.systemUTC()).emitir(ana).token();

        assertThatThrownBy(() -> lector.decode(ajeno)).isInstanceOf(JwtException.class);
    }

    @Test
    void unTokenVencidoSeRechaza() {
        Clock haceDiezHoras = Clock.fixed(Instant.now().minus(Duration.ofHours(10)), ZoneOffset.UTC);
        String viejo = new ServicioJwt(config.emisorJwt(), Duration.ofHours(8), haceDiezHoras).emitir(ana).token();

        assertThatThrownBy(() -> lector.decode(viejo)).isInstanceOf(JwtException.class);
    }

    @Test
    void unSecretoCortoNoDejaArrancar() {
        assertThatThrownBy(() -> new ConfiguracionSeguridad(new ObjectMapper(), "corto"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32");
    }
}
