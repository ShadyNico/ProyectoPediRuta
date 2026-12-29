package ec.pediruta.despacho;

import ec.pediruta.remoto.PedidoRemoto;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DespachoTest {

    private final OffsetDateTime ahora = OffsetDateTime.now();
    private final Camion camion = new Camion("PBA-1234", "Juan Pérez", null, "Norte", new BigDecimal("1500"), true);

    private static PedidoRemoto pedido() {
        return new PedidoRemoto(1L, "Tienda", "Av. Quito", "LISTO", BigDecimal.TEN, BigDecimal.ONE,
                java.util.List.of(), -0.25, -79.17, "Centro", null, null, "tienda");
    }

    private Despacho oferta() {
        return new Despacho(new PedidoReparto(pedido()), camion, ahora, Duration.ofSeconds(60));
    }

    @Test
    void aceptarDentroDelPlazoYLuegoEntregar() {
        Despacho d = oferta();
        d.aceptar(ahora.plusSeconds(30));
        d.entregar(ahora.plusMinutes(20));

        assertThat(d.getEstado()).isEqualTo(EstadoDespacho.ENTREGADO);
        assertThat(d.getEntregadoEn()).isNotNull();
    }

    @Test
    void noSePuedeAceptarDespuesDe60Segundos() {
        Despacho d = oferta();
        assertThatThrownBy(() -> d.aceptar(ahora.plusSeconds(61)))
                .isInstanceOf(DespachoInvalidoException.class)
                .hasMessageContaining("venció");
        assertThat(d.vencida(ahora.plusSeconds(61))).isTrue();
    }

    @Test
    void unaOfertaRespondidaNoSePuedeResponderOtraVez() {
        Despacho d = oferta();
        d.rechazar(ahora.plusSeconds(10));

        assertThatThrownBy(() -> d.aceptar(ahora.plusSeconds(20))).isInstanceOf(DespachoInvalidoException.class);
        assertThatThrownBy(() -> d.expirar(ahora.plusSeconds(70))).isInstanceOf(DespachoInvalidoException.class);
    }

    @Test
    void noSePuedeEntregarSinAceptar() {
        assertThatThrownBy(() -> oferta().entregar(ahora)).isInstanceOf(DespachoInvalidoException.class);
    }

    @Test
    void elCamionSoloSeReservaSiEstaLibreYEnTurno() {
        Camion c = new Camion("PBE-3456", "Carlos", null, "Norte", new BigDecimal("800"), false);
        assertThatThrownBy(c::reservarParaOferta).isInstanceOf(DespachoInvalidoException.class);

        c.cambiarTurno(true);
        c.reservarParaOferta();
        assertThat(c.getEstado()).isEqualTo(EstadoCamion.OFERTA);
        assertThatThrownBy(() -> c.cambiarTurno(false))
                .hasMessageContaining("antes de salir de turno");
    }
}
