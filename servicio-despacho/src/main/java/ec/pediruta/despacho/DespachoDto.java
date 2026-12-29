package ec.pediruta.despacho;

import ec.pediruta.remoto.PedidoRemoto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/** Lo que ve el chofer de una oferta o entrega. */
public record DespachoDto(
        Long id,
        EstadoDespacho estado,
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
        List<PedidoRemoto.Item> items) {

    public static DespachoDto de(Despacho d) {
        PedidoReparto p = d.getPedido();
        Camion c = d.getCamion();
        return new DespachoDto(d.getId(), d.getEstado(), c.getPlaca(), c.getChofer(),
                d.getOfrecidoEn(), d.getExpiraEn(), p.getId(), p.getCliente(), p.getDireccion(),
                p.getZona(), p.getLat(), p.getLon(), p.getPesoKg(), p.getTotal(), p.getItems());
    }
}
