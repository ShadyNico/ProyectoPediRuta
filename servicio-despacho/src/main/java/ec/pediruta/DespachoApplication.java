package ec.pediruta;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Servicio de Despacho (Sprint 5), puerto 8081. Antes era un paquete del backend; ahora es
 * un programa aparte con su propia base (pediruta_despacho). Habla con Pedidos por RPC
 * (OpenFeign) y por colas (RabbitMQ), nunca leyendo sus tablas.
 */
@SpringBootApplication
public class DespachoApplication {

    public static void main(String[] args) {
        SpringApplication.run(DespachoApplication.class, args);
    }
}
