package ec.pediruta.seguridad;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Emite el token JWT del login. Lleva dentro quién es (sub), su rol, su nombre
 * y, si es chofer, su placa. Está firmado: si alguien cambia "CLIENTE" por "ADMIN",
 * la firma deja de coincidir y el servidor lo rechaza.
 */
@Service
public class ServicioJwt {

    public static final String EMISOR = "pediruta";

    private final JwtEncoder codificador;
    private final Duration duracion;
    private final Clock reloj;

    @Autowired
    public ServicioJwt(JwtEncoder codificador,
                       @Value("${pediruta.seguridad.minutos-token:480}") long minutos) {
        this(codificador, Duration.ofMinutes(minutos), Clock.systemUTC());
    }

    ServicioJwt(JwtEncoder codificador, Duration duracion, Clock reloj) {
        this.codificador = codificador;
        this.duracion = duracion;
        this.reloj = reloj;
    }

    public TokenEmitido emitir(Usuario usuario) {
        Instant ahora = reloj.instant();
        Instant expira = ahora.plus(duracion);
        JwtClaimsSet.Builder datos = JwtClaimsSet.builder()
                .issuer(EMISOR)
                .subject(usuario.getUsuario())
                .id(UUID.randomUUID().toString())
                .issuedAt(ahora)
                .expiresAt(expira)
                .claim("rol", usuario.getRol().name())
                .claim("nombre", usuario.getNombre());
        if (usuario.getPlaca() != null) {
            datos.claim("placa", usuario.getPlaca());
        }
        JwsHeader cabecera = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = codificador.encode(JwtEncoderParameters.from(cabecera, datos.build())).getTokenValue();
        return new TokenEmitido(token, expira);
    }

    public record TokenEmitido(String token, Instant expiraEn) {
    }
}
