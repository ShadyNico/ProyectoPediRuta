package ec.pediruta.seguridad;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.time.Instant;

/** Token corto (10 min) con el que este servicio se identifica ante los demás. */
public class TokenServicio {

    private static final Duration DURACION = Duration.ofMinutes(10);

    private final JwtEncoder emisor;
    private final String nombre;
    private String token;
    private Instant expira = Instant.EPOCH;

    public TokenServicio(SecretKey clave, String nombre) {
        this.emisor = new NimbusJwtEncoder(new ImmutableSecret<>(clave));
        this.nombre = nombre;
    }

    public synchronized String actual() {
        Instant ahora = Instant.now();
        if (ahora.isAfter(expira.minusSeconds(60))) { // se renueva 1 minuto antes de vencer
            expira = ahora.plus(DURACION);
            JwtClaimsSet datos = JwtClaimsSet.builder()
                    .issuer(ConfiguracionSeguridad.EMISOR)
                    .subject(nombre)
                    .issuedAt(ahora)
                    .expiresAt(expira)
                    .claim("rol", Rol.SERVICIO.name())
                    .claim("nombre", nombre)
                    .build();
            token = emisor.encode(JwtEncoderParameters.from(
                    JwsHeader.with(MacAlgorithm.HS256).build(), datos)).getTokenValue();
        }
        return token;
    }
}
