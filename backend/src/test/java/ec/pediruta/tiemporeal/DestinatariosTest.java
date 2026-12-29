package ec.pediruta.tiemporeal;

import ec.pediruta.mensajeria.DespachoDto;
import ec.pediruta.pedidos.EstadoPedido;
import ec.pediruta.pedidos.PedidoDto;
import ec.pediruta.seguridad.Rol;
import ec.pediruta.seguridad.UsuarioSesion;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Cada usuario conectado por WebSocket recibe solo lo que le corresponde. */
class DestinatariosTest {

    private static final Instant MANANA = Instant.now().plusSeconds(86_400);
    private final UsuarioSesion bodega = new UsuarioSesion("bodega", "Bodega", Rol.BODEGA, null, MANANA);
    private final UsuarioSesion tienda = new UsuarioSesion("tienda", "Tienda", Rol.CLIENTE, null, MANANA);
    private final UsuarioSesion despensa = new UsuarioSesion("despensa", "Despensa", Rol.CLIENTE, null, MANANA);
    private final UsuarioSesion ana = new UsuarioSesion("ana", "Ana", Rol.CHOFER, "PBC-5678", MANANA);
    private final UsuarioSesion juan = new UsuarioSesion("juan", "Juan", Rol.CHOFER, "PBA-1234", MANANA);

    private final PedidoDto pedidoDeTienda = new PedidoDto(1L, "Tienda", "Av. Quito", EstadoPedido.PENDIENTE,
            OffsetDateTime.now(), OffsetDateTime.now(), BigDecimal.TEN, BigDecimal.ONE, List.of(),
            -0.25, -79.17, "Centro", null, null, null, "tienda");
    private final DespachoDto ofertaParaAna = new DespachoDto(9L, "OFRECIDO", "PBC-5678", "Ana",
            OffsetDateTime.now(), OffsetDateTime.now().plusSeconds(60), 1L, "Tienda", "Av. Quito", "Centro",
            -0.25, -79.17, BigDecimal.ONE, BigDecimal.TEN, List.of());
    private final Object posicion = Map.of("placa", "PBA-1234");

    @Test
    void laBodegaRecibeTodo() {
        assertThat(Destinatarios.tipoPara(bodega, "pedido", pedidoDeTienda)).isEqualTo("pedido");
        assertThat(Destinatarios.tipoPara(bodega, "despacho", ofertaParaAna)).isEqualTo("despacho");
        assertThat(Destinatarios.tipoPara(bodega, "posicion", posicion)).isEqualTo("posicion");
    }

    @Test
    void unClienteVeSusPedidosYDeLosAjenosSoloElAvisoDeStock() {
        assertThat(Destinatarios.tipoPara(tienda, "pedido", pedidoDeTienda)).isEqualTo("pedido");
        assertThat(Destinatarios.tipoPara(despensa, "pedido", pedidoDeTienda)).isEqualTo("stock");
    }

    @Test
    void unClienteNoVeLaFlotaNiLasOfertas() {
        assertThat(Destinatarios.tipoPara(tienda, "posicion", posicion)).isNull();
        assertThat(Destinatarios.tipoPara(tienda, "despacho", ofertaParaAna)).isNull();
    }

    @Test
    void cadaChoferRecibeSoloLasOfertasDeSuCamion() {
        assertThat(Destinatarios.tipoPara(ana, "despacho", ofertaParaAna)).isEqualTo("despacho");
        assertThat(Destinatarios.tipoPara(juan, "despacho", ofertaParaAna)).isNull();
        assertThat(Destinatarios.tipoPara(ana, "pedido", pedidoDeTienda)).isNull();
        assertThat(Destinatarios.tipoPara(ana, "posicion", posicion)).isNull();
    }
}
