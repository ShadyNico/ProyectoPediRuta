package ec.pediruta.mensajeria;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.FanoutExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Colas de RabbitMQ (Sprint 5). Los tres servicios declaran lo MISMO, así no importa
 * cuál arranca primero: las colas ya existen y ningún mensaje se pierde.
 *
 *   Pedidos  ── pedido.listo ───────►  despacho.pedidos        ─► Servicio de Despacho
 *            ── pedido.* ───────────►  notificaciones.pedidos  ─► Servicio de Notificaciones
 *   Despacho ── despacho.* ─────────►  pedidos.despachos       ─► Pedidos (y su WebSocket)
 *            ── despacho.* ─────────►  notificaciones.despachos ─► Notificaciones
 *
 * Son duraderas: si un servicio está apagado, sus mensajes lo esperan. Un mensaje que
 * falla 3 veces va a "pediruta.muertos" para revisarlo, y no frena a los demás.
 */
@Configuration
@EnableScheduling
public class Topologia {

    public static final String EVENTOS = "pediruta.eventos";
    public static final String MUERTOS = "pediruta.muertos";
    public static final String DESPACHO_PEDIDOS = "despacho.pedidos";
    public static final String PEDIDOS_DESPACHOS = "pedidos.despachos";
    public static final String NOTIFICACIONES_PEDIDOS = "notificaciones.pedidos";
    public static final String NOTIFICACIONES_DESPACHOS = "notificaciones.despachos";

    @Bean
    public Declarables colas() {
        TopicExchange eventos = new TopicExchange(EVENTOS);
        FanoutExchange muertos = new FanoutExchange(MUERTOS);
        Queue colaMuertos = QueueBuilder.durable(MUERTOS).build();
        Queue despachoPedidos = duradera(DESPACHO_PEDIDOS);
        Queue pedidosDespachos = duradera(PEDIDOS_DESPACHOS);
        Queue avisosPedidos = duradera(NOTIFICACIONES_PEDIDOS);
        Queue avisosDespachos = duradera(NOTIFICACIONES_DESPACHOS);
        Binding alMorir = BindingBuilder.bind(colaMuertos).to(muertos);
        return new Declarables(eventos, muertos, colaMuertos, despachoPedidos, pedidosDespachos,
                avisosPedidos, avisosDespachos, alMorir,
                BindingBuilder.bind(despachoPedidos).to(eventos).with("pedido.listo"),
                BindingBuilder.bind(pedidosDespachos).to(eventos).with("despacho.*"),
                BindingBuilder.bind(avisosPedidos).to(eventos).with("pedido.*"),
                BindingBuilder.bind(avisosDespachos).to(eventos).with("despacho.*"));
    }

    @Bean
    public Jackson2JsonMessageConverter mensajesEnJson(ObjectMapper json) {
        return new Jackson2JsonMessageConverter(json);
    }

    private static Queue duradera(String nombre) {
        return QueueBuilder.durable(nombre).deadLetterExchange(MUERTOS).build();
    }
}
