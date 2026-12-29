package ec.pediruta.tiemporeal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * Publica el canal WebSocket en ws://localhost:8080/ws/eventos?access_token=... (tema 1.4).
 *
 * Sprint 4: el token lo revisa Spring Security antes de abrir la conexión, y solo se
 * aceptan páginas de los orígenes permitidos (evita que una página ajena se conecte
 * usando la sesión de alguien).
 */
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final CanalEventos canal;
    private final String[] origenes;

    public WebSocketConfig(CanalEventos canal, @Value("${pediruta.seguridad.origenes-ws}") String[] origenes) {
        this.canal = canal;
        this.origenes = origenes;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registro) {
        registro.addHandler(canal, "/ws/eventos").setAllowedOriginPatterns(origenes);
    }
}
