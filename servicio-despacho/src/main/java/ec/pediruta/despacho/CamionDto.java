package ec.pediruta.despacho;

import java.math.BigDecimal;

public record CamionDto(
        String placa,
        String chofer,
        String telefono,
        String zona,
        BigDecimal capacidadKg,
        boolean enTurno,
        EstadoCamion estado) {

    public static CamionDto de(Camion c) {
        return new CamionDto(c.getPlaca(), c.getChofer(), c.getTelefono(), c.getZona(),
                c.getCapacidadKg(), c.isEnTurno(), c.getEstado());
    }
}
