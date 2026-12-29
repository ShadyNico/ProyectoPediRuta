package ec.pediruta.mensajeria;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;

/**
 * Patrón "bandeja de salida" (transactional outbox).
 *
 * Problema: guardar en la base y enviar a RabbitMQ son dos sistemas distintos. Si el
 * programa se cae entre los dos pasos, el pedido quedaría guardado pero nadie se enteraría.
 *
 * Solución: el evento se guarda en la MISMA transacción que el cambio (o los dos o ninguno)
 * y un proceso lo envía después. Si RabbitMQ está apagado, el evento espera en la tabla.
 * Puede llegar repetido, por eso quienes lo reciben toleran duplicados (idempotencia).
 */
@Slf4j
@Component
public class BandejaSalida {

    private static final long ESPERA_CONFIRMACION_MS = 3000;

    private final EventoSalidaRepository eventos;
    private final RabbitTemplate rabbit;
    private final ObjectMapper json;
    private volatile boolean sinConexion;

    public BandejaSalida(EventoSalidaRepository eventos, RabbitTemplate rabbit, ObjectMapper json) {
        this.eventos = eventos;
        this.rabbit = rabbit;
        this.json = json;
    }

    /** Debe llamarse dentro de la transacción que cambia los datos. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void guardar(String ruta, String eventoId, Object mensaje) {
        try {
            eventos.save(new EventoSalida(eventoId, ruta, json.writeValueAsString(mensaje)));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("No se pudo convertir el evento " + ruta + " a JSON", e);
        }
    }

    @Scheduled(fixedDelay = 500)
    public void enviarPendientes() {
        for (EventoSalida evento : eventos.findTop50ByEnviadoEnIsNullOrderByIdAsc()) {
            try {
                enviar(evento);
            } catch (AmqpException e) {
                if (!sinConexion) {
                    log.warn("RabbitMQ no responde: los eventos esperan en la base ({})", e.getMessage());
                }
                sinConexion = true;
                return; // se mantiene el orden: no se envía el siguiente hasta poder con este
            }
            if (sinConexion) {
                log.info("RabbitMQ volvió: se envían los eventos que esperaban");
                sinConexion = false;
            }
            eventos.marcarEnviado(evento.getId(), OffsetDateTime.now());
            log.debug("Evento {} enviado", evento.getRuta());
        }
    }

    /** Se conservan 7 días por si hay que investigar algo. */
    @Scheduled(initialDelay = 60_000, fixedDelay = 86_400_000)
    public void limpiar() {
        eventos.borrarEnviadosAntesDe(OffsetDateTime.now().minusDays(7));
    }

    private void enviar(EventoSalida evento) {
        Message mensaje = MessageBuilder.withBody(evento.getContenido().getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setContentEncoding(StandardCharsets.UTF_8.name())
                .setMessageId(evento.getEventoId())
                .build();
        rabbit.invoke(operaciones -> {
            operaciones.send(Topologia.EVENTOS, evento.getRuta(), mensaje);
            operaciones.waitForConfirmsOrDie(ESPERA_CONFIRMACION_MS);
            return null;
        });
    }
}
