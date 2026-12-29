package ec.pediruta.despacho;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AsignacionPorTiempoDeRutaTest {

    private final EstrategiaAsignacion estrategia = new AsignacionPorTiempoDeRuta();
    private final EstrategiaAsignacion.Solicitud pedido =
            new EstrategiaAsignacion.Solicitud("Centro", new BigDecimal("50"));

    private static EstrategiaAsignacion.Candidato candidato(String placa, String zona, Double km, Double minutos) {
        return new EstrategiaAsignacion.Candidato(
                new Camion(placa, "Chofer", null, zona, new BigDecimal("1000"), true), 0, km, minutos);
    }

    @Test
    void eligeAlQueLlegaAntesAunqueOtroEsteMasCercaEnLineaRecta() {
        var cercaPeroLento = candidato("PBA-1234", "Centro", 0.5, 9.0);
        var lejosPeroRapido = candidato("PBC-5678", "Centro", 1.2, 4.0);

        assertThat(estrategia.elegir(pedido, List.of(cercaPeroLento, lejosPeroRapido)))
                .contains(lejosPeroRapido.camion());
    }

    @Test
    void laZonaSigueSiendoLoPrimero() {
        var otraZona = candidato("PBD-9012", "Sur", 0.2, 1.0);
        var suZona = candidato("PBC-5678", "Centro", 3.0, 12.0);

        assertThat(estrategia.elegir(pedido, List.of(otraZona, suZona))).contains(suZona.camion());
    }

    @Test
    void sinPosicionGpsQuedaDespuesDeLosQueSiSeConocen() {
        var sinGps = candidato("PBA-1234", "Centro", null, null);
        var conGps = candidato("PBC-5678", "Centro", 5.0, 15.0);

        assertThat(estrategia.elegir(pedido, List.of(sinGps, conGps))).contains(conGps.camion());
    }
}
