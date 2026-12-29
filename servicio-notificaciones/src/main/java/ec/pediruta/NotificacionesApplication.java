package ec.pediruta;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Servicio de Notificaciones (Sprint 5), puerto 8082, con su propia base.
 * Solo escucha las colas: nadie lo llama ni lo espera. Si se apaga, la tienda sigue
 * vendiendo y, al volver, recibe los avisos que quedaron en RabbitMQ.
 */
@SpringBootApplication
public class NotificacionesApplication {

    public static void main(String[] args) {
        SpringApplication.run(NotificacionesApplication.class, args);
    }
}
