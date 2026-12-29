package ec.pediruta.pedidos;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PedidoAutorTest {

    @Test
    void unPedidoEsDeQuienLoCreo() {
        Pedido pedido = new Pedido("Tienda La Esquina", "Av. Quito");
        pedido.registrarAutor("tienda");

        assertThat(pedido.esDe("TIENDA")).isTrue();
        assertThat(pedido.esDe("despensa")).isFalse();
        assertThat(pedido.esDe(null)).isFalse();
    }

    @Test
    void unPedidoAnteriorAlLoginNoEsDeNingunCliente() {
        assertThat(new Pedido("Tienda", "Av. Quito").esDe("tienda")).isFalse();
    }
}
