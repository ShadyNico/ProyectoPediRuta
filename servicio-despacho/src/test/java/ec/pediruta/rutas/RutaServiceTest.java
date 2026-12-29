package ec.pediruta.rutas;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RutaServiceTest {

    private static final RutaService RUTAS = new RutaService();

    @BeforeAll
    static void cargar() {
        RUTAS.cargar();
    }

    @Test
    void deLaBodegaAlNorteDaUnaRutaCreible() {
        RutaService.Ruta r = RUTAS.ruta(-0.2560, -79.1680, -0.2250, -79.1700);
        double rectaM = Grafo.metrosEntre(-0.2560, -79.1680, -0.2250, -79.1700);

        assertThat(r.metros()).isBetween(rectaM * 0.9, rectaM * 3);
        assertThat(r.metros() / r.segundos() * 3.6).as("km/h promedio").isBetween(15.0, 70.0);
        assertThat(r.linea()).hasSizeGreaterThan(10);
        assertThat(r.calles()).isNotEmpty();
    }

    @Test
    void laComparacionTraeLosTresConElMismoTiempoDeViaje() {
        RutaService.Comparacion c = RUTAS.comparar(-0.2560, -79.1680, -0.2870, -79.1950);

        assertThat(c.algoritmos()).extracting(RutaService.Medicion::algoritmo)
                .containsExactly("Dijkstra", "A*", "A* mejorado");
        assertThat(c.algoritmos()).allSatisfy(m -> {
            assertThat(Math.abs(m.segundos() - c.ruta().segundos())).isLessThan(0.001);
            assertThat(m.vistos()).hasSize(m.revisados());
        });
    }

    @Test
    void unPuntoFueraDeLaCiudadSeRechaza() {
        assertThatThrownBy(() -> RUTAS.ruta(-0.2560, -79.1680, -2.19, -79.88)) // Guayaquil
                .isInstanceOf(RutaNoDisponibleException.class);
    }
}
