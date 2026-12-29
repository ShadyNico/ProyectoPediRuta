package ec.pediruta.rutas;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * El motor de búsqueda que comparten los tres algoritmos (patrón Método Plantilla).
 *
 * Mantiene una frontera de cruces por revisar. Siempre saca el más prometedor (segundos
 * recorridos + segundos estimados que faltan), mira las calles que salen de él y anota si por
 * ahí se llega antes a sus vecinos. Termina cuando saca el destino.
 */
public abstract class Buscador {

    protected final Grafo grafo;
    /** Los arreglos de trabajo se reutilizan, uno por hilo: crear 11 500 posiciones por búsqueda es lento. */
    private final ThreadLocal<Memoria> memoria;

    protected Buscador(Grafo grafo) {
        this.grafo = grafo;
        this.memoria = ThreadLocal.withInitial(() -> new Memoria(grafo.nodos));
    }

    public abstract String nombre();

    /** Prepara la estimación para este destino. */
    protected abstract Heuristica heuristica(int origen, int destino);

    public Resultado buscar(int origen, int destino) {
        return buscar(origen, destino, false);
    }

    /** @param anotar true para devolver qué cruces se revisaron (solo para dibujarlos) */
    public Resultado buscar(int origen, int destino, boolean anotar) {
        long empezo = System.nanoTime();
        Memoria m = memoria.get();
        int vez = m.nuevaBusqueda();
        Heuristica estimar = heuristica(origen, destino);
        List<Integer> anotados = anotar ? new ArrayList<>() : null;

        m.tocar(origen, vez, estimar);
        m.costo[origen] = 0;
        m.llegada[origen] = -1;
        m.cola.ponerOBajar(origen, m.falta[origen]);
        int revisados = 0;
        boolean encontrado = false;

        while (!m.cola.vacia()) {
            int nodo = m.cola.sacarMenor();
            m.cerrado[nodo] = true;
            revisados++;
            if (anotar) {
                anotados.add(nodo);
            }
            if (nodo == destino) {
                encontrado = true;
                break;
            }
            for (int e = grafo.inicio[nodo]; e < grafo.inicio[nodo + 1]; e++) {
                int vecino = grafo.destino[e];
                m.tocar(vecino, vez, estimar);
                double nuevo = m.costo[nodo] + grafo.segundos[e];
                if (!m.cerrado[vecino] && nuevo < m.costo[vecino]) {
                    m.costo[vecino] = nuevo;
                    m.llegada[vecino] = e;
                    m.cola.ponerOBajar(vecino, nuevo + m.falta[vecino]);
                }
            }
        }
        if (!encontrado) {
            return new Resultado(nombre(), false, 0, 0, revisados, 0, new int[0], anotados);
        }
        int[] camino = m.camino(destino, grafo);
        double metros = 0;
        for (int e : camino) {
            metros += grafo.metros[e];
        }
        return new Resultado(nombre(), true, m.costo[destino], metros, revisados,
                (System.nanoTime() - empezo) / 1000.0, camino, anotados);
    }

    /**
     * @param segundos    tiempo de viaje de la ruta
     * @param revisados   cruces que hubo que revisar: la medida justa, no depende de la computadora
     * @param microseg    cuánto tardó el cálculo
     * @param aristas     tramos de calle, en orden
     * @param nodosVistos cruces revisados, en orden; null si no se pidieron
     */
    public record Resultado(String algoritmo, boolean encontrado, double segundos, double metros, int revisados,
                            double microseg, int[] aristas, List<Integer> nodosVistos) {
    }

    private static final class Memoria {
        final double[] costo;
        final double[] falta;
        final int[] llegada;
        final boolean[] cerrado;
        final int[] sello; // en qué búsqueda se usó cada nodo: evita limpiar todo cada vez
        final ColaPrioridad cola;
        int actual;

        Memoria(int n) {
            costo = new double[n];
            falta = new double[n];
            llegada = new int[n];
            cerrado = new boolean[n];
            sello = new int[n];
            cola = new ColaPrioridad(n);
        }

        int nuevaBusqueda() {
            cola.vaciar();
            if (++actual == Integer.MAX_VALUE) {
                Arrays.fill(sello, 0);
                actual = 1;
            }
            return actual;
        }

        void tocar(int nodo, int vez, Heuristica estimar) {
            if (sello[nodo] != vez) {
                sello[nodo] = vez;
                costo[nodo] = Double.MAX_VALUE;
                cerrado[nodo] = false;
                falta[nodo] = estimar.segundosHastaDestino(nodo);
            }
        }

        int[] camino(int destino, Grafo grafo) {
            int largo = 0;
            for (int n = destino; llegada[n] >= 0; n = grafo.origen[llegada[n]]) {
                largo++;
            }
            int[] camino = new int[largo];
            for (int n = destino; llegada[n] >= 0; n = grafo.origen[llegada[n]]) {
                camino[--largo] = llegada[n];
            }
            return camino;
        }
    }
}
