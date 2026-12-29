package ec.pediruta.seguridad;

import com.fasterxml.jackson.databind.ObjectMapper;
import ec.pediruta.comun.Auditoria;
import ec.pediruta.comun.ErrorRespuesta;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Reglas de acceso del servicio de Despacho. Valida el mismo token del login sin consultar
 * a nadie: basta la clave compartida. Que el chofer use su camión lo revisa Sesion.
 */
@Configuration
public class ConfiguracionSeguridad {

    /** Quien emite los tokens del login: el servicio de Pedidos. */
    public static final String EMISOR = "pediruta";

    private final ObjectMapper json;
    private final SecretKey clave;

    public ConfiguracionSeguridad(ObjectMapper json, @Value("${pediruta.seguridad.secreto}") String secreto) {
        this.json = json;
        if (secreto == null || secreto.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(
                    "pediruta.seguridad.secreto debe tener al menos 32 caracteres (clave HS256)");
        }
        this.clave = new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    public SecurityFilterChain reglas(HttpSecurity http) throws Exception {
        http
                .csrf(c -> c.disable())
                .httpBasic(b -> b.disable())
                .formLogin(f -> f.disable())
                .logout(l -> l.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/camiones").hasAnyRole("BODEGA", "ADMIN", "CHOFER")
                        .requestMatchers("/api/camiones/*/turno", "/api/camiones/*/despacho",
                                "/api/camiones/*/ruta").hasAnyRole("CHOFER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/rutas/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/despachos").hasAnyRole("BODEGA", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/despachos/*/*").hasAnyRole("CHOFER", "ADMIN")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(o -> o
                        .authenticationEntryPoint(sinSesion())
                        .accessDeniedHandler(sinPermiso())
                        .jwt(j -> j.jwtAuthenticationConverter(rolesDesdeToken())))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(sinSesion())
                        .accessDeniedHandler(sinPermiso()))
                .addFilterAfter(new FiltroUsuarioMdc(), BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public JwtDecoder lectorJwt() {
        NimbusJwtDecoder lector = NimbusJwtDecoder.withSecretKey(clave).macAlgorithm(MacAlgorithm.HS256).build();
        // Revisa firma, fecha de vencimiento (con 60 s de tolerancia entre relojes) y emisor
        lector.setJwtValidator(JwtValidators.createDefaultWithIssuer(EMISOR));
        return lector;
    }

    @Bean
    public TokenServicio tokenServicio() {
        return new TokenServicio(clave, "servicio-despacho");
    }

    /** El claim "rol":"CHOFER" se convierte en el permiso ROLE_CHOFER. */
    private static JwtAuthenticationConverter rolesDesdeToken() {
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("rol");
        roles.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter conversor = new JwtAuthenticationConverter();
        conversor.setJwtGrantedAuthoritiesConverter(roles);
        return conversor;
    }

    private AuthenticationEntryPoint sinSesion() {
        return (peticion, respuesta, error) -> {
            respuesta.setHeader("WWW-Authenticate", "Bearer");
            escribir(respuesta, 401, mensajeSinSesion(error));
        };
    }

    private AccessDeniedHandler sinPermiso() {
        return (peticion, respuesta, error) -> {
            Auditoria.registrar("ACCESO_DENEGADO", ruta(peticion));
            escribir(respuesta, 403, "No tienes permiso para esta acción");
        };
    }

    private static String mensajeSinSesion(AuthenticationException error) {
        return error instanceof OAuth2AuthenticationException
                ? "Tu sesión venció o no es válida. Vuelve a iniciar sesión"
                : "Inicia sesión para continuar";
    }

    private static String ruta(HttpServletRequest peticion) {
        return peticion.getMethod() + " " + peticion.getRequestURI();
    }

    private void escribir(HttpServletResponse respuesta, int codigo, String mensaje) throws IOException {
        respuesta.setStatus(codigo);
        respuesta.setCharacterEncoding(StandardCharsets.UTF_8.name());
        respuesta.setContentType(MediaType.APPLICATION_JSON_VALUE);
        json.writeValue(respuesta.getOutputStream(), ErrorRespuesta.de(codigo, mensaje));
    }
}
