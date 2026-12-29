package ec.pediruta.remoto;

import java.math.BigDecimal;
import java.util.List;

/** Un pedido tal como lo entrega el servicio de Pedidos (solo los datos que usa Despacho). */
public record PedidoRemoto(
        Long id,
        String cliente,
        String direccion,
        String estado,
        BigDecimal total,
        BigDecimal pesoKg,
        List<Item> items,
        Double lat,
        Double lon,
        String zona,
        String placaAsignada,
        String choferAsignado,
        String creadoPor) {

    public record Item(Long productoId, String nombre, int cantidad, BigDecimal precioUnitario, BigDecimal subtotal) {
    }
}
