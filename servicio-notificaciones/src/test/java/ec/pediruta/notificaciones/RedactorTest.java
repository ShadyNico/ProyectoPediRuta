package ec.pediruta.notificaciones;

import ec.pediruta.mensajeria.DespachoMensaje;
import ec.pediruta.mensajeria.PedidoMensaje;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RedactorTest {

    private static PedidoMensaje pedido(String estado, String autor) {
        return new PedidoMensaje("e1", null, new PedidoMensaje.Pedido(7L, "Tienda La Esquina", estado, "Centro",
                "PBC-5678", "Ana Toapanta", autor));
    }

    @Test
    void unPedidoNuevoAvisaALaBodega() {
        assertThat(Redactor.redactar(pedido("PENDIENTE", "tienda"))).singleElement()
                .satisfies(a -> assertThat(a.destino()).isEqualTo("rol:BODEGA"));
    }

    @Test
    void cuandoSaleSeLeDiceAlClienteQuienLoLleva() {
        assertThat(Redactor.redactar(pedido("EN_CAMINO", "tienda"))).singleElement().satisfies(a -> {
            assertThat(a.destino()).isEqualTo("usuario:tienda");
            assertThat(a.texto()).contains("Ana Toapanta", "PBC-5678");
        });
    }

    @Test
    void unPedidoSinDuenoNoAvisaANadie() {
        assertThat(Redactor.redactar(pedido("ENTREGADO", null))).isEmpty();
    }

    @Test
    void laOfertaLeLlegaSoloAEseCamion() {
        var oferta = new DespachoMensaje("e2", null, "OFRECIDO", 7L,
                new DespachoMensaje.Despacho("PBC-5678", "Ana Toapanta", "Tienda La Esquina", "Centro"));
        assertThat(Redactor.redactar(oferta)).singleElement()
                .satisfies(a -> assertThat(a.destino()).isEqualTo("placa:PBC-5678"));
    }

    @Test
    void sinChoferAvisaALaBodegaAunqueNoHayaCamion() {
        assertThat(Redactor.redactar(new DespachoMensaje("e3", null, "SIN_CHOFER", 7L, null))).singleElement()
                .satisfies(a -> assertThat(a.destino()).isEqualTo("rol:BODEGA"));
    }
}
