package ec.pediruta.despacho;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AsignacionPorZonaYCercaniaTest {

    private final EstrategiaAsignacion estrategia = new AsignacionPorZonaYCercania();
    private final EstrategiaAsignacion.Solicitud pedidoNorte =
            new EstrategiaAsignacion.Solicitud("Norte", new BigDecimal("100"));

    private static Camion camion(String placa, String zona, String capacidad) {
        return new Camion(placa, "Chofer " + placa, null, zona, new BigDecimal(capacidad), true);
    }

    private static EstrategiaAsignacion.Candidato candidato(Camion c, long entregas, Double km) {
        return new EstrategiaAsignacion.Candidato(c, entregas, km, null);
    }

    @Test
    void prefiereLaMismaZonaAunqueEsteMasLejos() {
        Camion sur = camion("PBD-9012", "Sur", "1500");
        Camion norte = camion("PBA-1234", "Norte", "1500");

        var elegido = estrategia.elegir(pedidoNorte, List.of(candidato(sur, 0, 0.5), candidato(norte, 0, 4.0)));

        assertThat(elegido).contains(norte);
    }

    @Test
    void dentroDeLaZonaEligeElMasCercano() {
        Camion lejos = camion("PBA-1234", "Norte", "1500");
        Camion cerca = camion("PBE-3456", "Norte", "1500");

        var elegido = estrategia.elegir(pedidoNorte, List.of(candidato(lejos, 0, 3.2), candidato(cerca, 0, 0.8)));

        assertThat(elegido).contains(cerca);
    }

    @Test
    void siNoSeSabeLaPosicionRepartePorEntregasDelDia() {
        Camion ocupado = camion("PBA-1234", "Norte", "1500");
        Camion descansado = camion("PBE-3456", "Norte", "1500");

        var elegido = estrategia.elegir(pedidoNorte,
                List.of(candidato(ocupado, 5, null), candidato(descansado, 1, null)));

        assertThat(elegido).contains(descansado);
    }

    @Test
    void enEmpateUsaElCamionMasPequenoQueAlcance() {
        Camion grande = camion("PBA-1234", "Norte", "1500");
        Camion pequeno = camion("PBE-3456", "Norte", "800");

        var elegido = estrategia.elegir(pedidoNorte, List.of(candidato(grande, 0, null), candidato(pequeno, 0, null)));

        assertThat(elegido).contains(pequeno);
    }

    @Test
    void sinCandidatosNoEligeNada() {
        assertThat(estrategia.elegir(pedidoNorte, List.of())).isEmpty();
    }
}
