package ec.pediruta.seguridad;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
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
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Reglas de acceso de toda la API (Sprint 4).
 *
 * Sin sesión en el servidor (STATELESS): cada petición se valida solo con su token.
 * CSRF se desactiva porque el token va en un encabezado y no en una cookie,
 * así otra página no puede "colarlo" en una petición falsa.
 */
@Configuration
public class ConfiguracionSeguridad {

    private static final String[] TODOS = {"ADMIN", "BODEGA", "CHOFER", "CLIENTE"};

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
                        // Públicos
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/salud", "/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/error").permitAll()

                        // Catálogo y zonas: cualquier usuario con sesión
                        .requestMatchers(HttpMethod.GET, "/api/productos", "/api/zonas", "/api/zonas/**").hasAnyRole(TODOS)
                        .requestMatchers(HttpMethod.PUT, "/api/productos/*/stock").hasAnyRole("BODEGA", "ADMIN")

                        // Pedidos: el cliente compra, la bodega prepara (el chofer no ve la lista)
                        .requestMatchers(HttpMethod.POST, "/api/pedidos").hasAnyRole("CLIENTE", "ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/pedidos/*/estado").hasAnyRole("BODEGA", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/pedidos", "/api/pedidos/*").hasAnyRole("CLIENTE", "BODEGA", "ADMIN")

                        // Métricas de los experimentos: solo administración
                        .requestMatchers("/api/metricas/**", "/api/camiones/metricas").hasRole("ADMIN")

                        // Posiciones GPS (la flota y el despacho están en su propio servicio, puerto 8081)
                        .requestMatchers(HttpMethod.GET, "/api/camiones/posiciones").hasAnyRole("BODEGA", "ADMIN")

                        // RPC entre servicios (Sprint 5): ninguna persona entra aquí, ni el administrador
                        .requestMatchers("/interno/**").hasRole("SERVICIO")

                        // Tiempo real: el token va en ?access_token= (el navegador no deja poner encabezados)
                        .requestMatchers("/ws/**").hasAnyRole(TODOS)

                        // Todo lo demás exige sesión (lo no previsto queda cerrado, no abierto)
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o
                        .bearerTokenResolver(lectorDeToken())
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
        lector.setJwtValidator(JwtValidators.createDefaultWithIssuer(ServicioJwt.EMISOR));
        return lector;
    }

    @Bean
    public JwtEncoder emisorJwt() {
        return new NimbusJwtEncoder(new ImmutableSecret<>(clave));
    }

    /** BCrypt: lento a propósito (10 rondas) para que adivinar claves robadas sea muy caro. */
    @Bean
    public PasswordEncoder codificadorClaves() {
        return new BCryptPasswordEncoder();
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

    /** Encabezado "Authorization: Bearer ..." en la API; parámetro ?access_token= solo en /ws. */
    private static BearerTokenResolver lectorDeToken() {
        DefaultBearerTokenResolver encabezado = new DefaultBearerTokenResolver();
        DefaultBearerTokenResolver webSocket = new DefaultBearerTokenResolver();
        webSocket.setAllowUriQueryParameter(true);
        return peticion -> peticion.getRequestURI().startsWith("/ws/")
                ? webSocket.resolve(peticion)
                : encabezado.resolve(peticion);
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
