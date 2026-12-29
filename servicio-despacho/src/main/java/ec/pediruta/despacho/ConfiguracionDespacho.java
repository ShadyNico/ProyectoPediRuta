package ec.pediruta.despacho;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Activa las tareas programadas (@Scheduled), como el vigilante de ofertas vencidas. */
@Configuration
@EnableScheduling
public class ConfiguracionDespacho {
}
