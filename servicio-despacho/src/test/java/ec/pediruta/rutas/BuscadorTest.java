package ec.pediruta.rutas;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class BuscadorTest {

    private static Grafo ciudad;
    private static List<Buscador> algoritmos;

    @BeforeAll
    static void cargar() {
        ciudad = Grafo.cargar();
        algoritmos = List.of(new Dijkstra(ciudad), new AEstrella(ciudad), new AEstrellaMejorado(ciudad));
    }

    /**
     * Mapa mínimo que se puede resolver a mano: ir de 0 a 2 directo cuesta 100 s, pero por el
     * cruce 1 cuesta 30 s. De 2 a 0 solo existe la calle directa (la otra es de un sentido).
     */
    private static Grafo pequeno() {
        return new Grafo(new double[]{0, 0.001, 0}, new double[]{0, 0.001, 0.002},
                List.of(new double[]{0, 2, 250, 100}, new double[]{2, 0, 250, 100},
                        new double[]{0, 1, 160, 15}, new double[]{1, 2, 160, 15}),
                List.of("Directa", "Directa", "Desvío", "Desvío"), List.of("", "", "", ""));
    }

    @Test
    void eligeElDesvioSiEsMasRapidoYRespetaElSentido() {
        Grafo g = pequeno();
        for (Buscador b : List.of(new Dijkstra(g), new AEstrella(g), new AEstrellaMejorado(g, 2, 2))) {
            assertThat(b.buscar(0, 2).segundos()).as(b.nombre()).isEqualTo(30);
            assertThat(b.buscar(0, 2).aristas()).hasSize(2);
            assertThat(b.buscar(2, 0).segundos()).as(b.nombre()).isEqualTo(100);
        }
    }

    @Test
    void elMismoOrigenYDestinoCuestaCero() {
        for (Buscador b : algoritmos) {
            assertThat(b.buscar(50, 50).segundos()).isZero();
            assertThat(b.buscar(50, 50).aristas()).isEmpty();
        }
    }

    @Test
    void losTresEncuentranLaRutaOptimaEnLaCiudadReal() {
        Random azar = new Random(2026);
        long[] revisados = new long[3];
        for (int i = 0; i < 300; i++) {
            int a = azar.nextInt(ciudad.nodos());
            int b = azar.nextInt(ciudad.nodos());
            double optimo = algoritmos.get(0).buscar(a, b).segundos();
            for (int j = 0; j < 3; j++) {
                Buscador.Resultado r = algoritmos.get(j).buscar(a, b);
                assertThat(r.encontrado()).isTrue();
                assertThat(r.segundos()).as(r.algoritmo()).isCloseTo(optimo, within(0.001));
                revisados[j] += r.revisados();
            }
        }
        assertThat(revisados[1]).as("A* revisa menos que Dijkstra").isLessThan(revisados[0]);
        assertThat(revisados[2]).as("el mejorado revisa menos que A*").isLessThan(revisados[1]);
    }

    @Test
    void laRutaEsContinuaYSumaLoQueDice() {
        Buscador.Resultado r = algoritmos.get(2).buscar(10, 9000);
        double suma = 0;
        int nodo = 10;
        for (int e : r.aristas()) {
            assertThat(ciudad.origen[e]).isEqualTo(nodo);
            nodo = ciudad.destino[e];
            suma += ciudad.segundos[e];
        }
        assertThat(nodo).isEqualTo(9000);
        assertThat(suma).isCloseTo(r.segundos(), within(0.001));
    }

    @Test
    void laEstimacionNuncaSePasaDeLoReal() {
        Random azar = new Random(5);
        for (int i = 0; i < 100; i++) {
            int destino = azar.nextInt(ciudad.nodos());
            for (Buscador b : algoritmos) {
                int nodo = azar.nextInt(ciudad.nodos());
                double real = algoritmos.get(0).buscar(nodo, destino).segundos();
                assertThat(b.heuristica(nodo, destino).segundosHastaDestino(nodo)).isLessThanOrEqualTo(real + 1e-6);
            }
        }
    }
}
