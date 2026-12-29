package ec.pediruta.comun;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FiltroTrazaTest {

    @Test
    void seRespetaElCodigoQueEnviaOtroServicio() {
        assertThat(FiltroTraza.traerOCrear("abc-123_x.9")).isEqualTo("abc-123_x.9");
    }

    @Test
    void sinCodigoSeCreaUnoNuevoDe12Caracteres() {
        assertThat(FiltroTraza.traerOCrear(null)).hasSize(12).matches("[0-9a-f]{12}");
        assertThat(FiltroTraza.traerOCrear(null)).isNotEqualTo(FiltroTraza.traerOCrear(null));
    }

    @Test
    void unCodigoConCaracteresRarosSeReemplaza() {
        // Evita que alguien meta saltos de línea o código en los logs (log injection)
        assertThat(FiltroTraza.traerOCrear("hola\nERROR falso")).hasSize(12).doesNotContain("\n");
    }
}
