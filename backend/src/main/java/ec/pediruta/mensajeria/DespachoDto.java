package ec.pediruta.mensajeria;

import ec.pediruta.pedidos.PedidoDto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Oferta o entrega tal como la envía el servicio de Despacho. Es una copia del contrato:
 * los servicios comparten el formato del mensaje, no el código ni la base de datos.
 */
public record DespachoDto(
        Long id,
        String estado,
        String placa,
        String chofer,
        OffsetDateTime ofrecidoEn,
        OffsetDateTime expiraEn,
        Long pedidoId,
        String cliente,
        String direccion,
        String zona,
        Double lat,
        Double lon,
        BigDecimal pesoKg,
        BigDecimal total,
        List<PedidoDto.Item> items) {
}
