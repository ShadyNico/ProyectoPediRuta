package ec.pediruta.rutas;

import java.util.Arrays;
import java.util.function.IntToDoubleFunction;

/**
 * A* mejorado: estima lo que falta con tiempos REALES de la ciudad en vez de la línea recta.
 *
 * Al arrancar elige unos pocos cruces de referencia en los bordes del mapa y calcula el tiempo
 * por las calles entre cada uno y todos los demás cruces. Con eso, por desigualdad triangular:
 *
 *     tiempo(nodo → destino) ≥ tiempo(nodo → R) − tiempo(destino → R)
 *     tiempo(nodo → destino) ≥ tiempo(R → destino) − tiempo(R → nodo)
 *
 * Toma la mayor de esas estimaciones y la línea recta. Sigue sin estimar de más (la ruta es
 * la óptima), pero ya conoce las calles lentas, los sentidos únicos y los desvíos.
 *
 * La idea de los puntos de referencia es la técnica ALT (Goldberg y Harrelson, 2005). Lo que
 * se hace aquí es aplicarla a Santo Domingo, combinarla con la línea recta y usar en cada
 * búsqueda solo las referencias que más ayudan para ese origen y destino.
 */
public final class AEstrellaMejorado extends Buscador {

    public static final int REFERENCIAS = 32;
    public static final int ACTIVAS = 8;
    /** Descuento mínimo para que un redondeo de decimales nunca haga estimar de más. */
    private static final double MARGEN = 1e-6;

    private final int activas;
    private final int[] referencias;
    private final double[][] desdeReferencia; // [referencia][nodo]
    private final double[][] haciaReferencia;
    private final double msPreparacion;

    public AEstrellaMejorado(Grafo grafo) {
        this(grafo, REFERENCIAS, ACTIVAS);
    }

    public AEstrellaMejorado(Grafo grafo, int cantidad, int activas) {
        super(grafo);
        long empezo = System.nanoTime();
        this.activas = Math.min(activas, cantidad);
        this.referencias = new int[cantidad];
        this.desdeReferencia = new double[cantidad][];
        this.haciaReferencia = new double[cantidad][];
        elegirReferencias();
        this.msPreparacion = (System.nanoTime() - empezo) / 1e6;
    }

    @Override
    public String nombre() {
        return "A* mejorado";
    }

    /** Cada referencia nueva es el cruce más lejano de las ya elegidas: quedan repartidas por los bordes. */
    private void elegirReferencias() {
        double[] cercania = new double[grafo.nodos];
        Arrays.fill(cercania, Double.MAX_VALUE);
        double[] tiempos = tiemposDesde(0, true);
        int siguiente = masLejano(n -> tiempos[n]);
        for (int r = 0; r < referencias.length; r++) {
            referencias[r] = siguiente;
            desdeReferencia[r] = tiemposDesde(siguiente, true);
            haciaReferencia[r] = tiemposDesde(siguiente, false);
            for (int n = 0; n < grafo.nodos; n++) {
                cercania[n] = Math.min(cercania[n], desdeReferencia[r][n] + haciaReferencia[r][n]);
            }
            siguiente = masLejano(n -> cercania[n]);
        }
    }

    private int masLejano(IntToDoubleFunction valor) {
        int mejor = 0;
        for (int n = 1; n < grafo.nodos; n++) {
            double v = valor.applyAsDouble(n);
            if (v < Double.MAX_VALUE && v > valor.applyAsDouble(mejor)) {
                mejor = n;
            }
        }
        return mejor;
    }

    /** Dijkstra a todo el mapa: hacia adelante (desde el nodo) o hacia atrás (hasta el nodo). */
    private double[] tiemposDesde(int inicio, boolean adelante) {
        double[] costo = new double[grafo.nodos];
        Arrays.fill(costo, Double.MAX_VALUE);
        ColaPrioridad cola = new ColaPrioridad(grafo.nodos);
        costo[inicio] = 0;
        cola.ponerOBajar(inicio, 0);
        int[] rango = adelante ? grafo.inicio : grafo.inicioInverso;
        while (!cola.vacia()) {
            int nodo = cola.sacarMenor();
            for (int i = rango[nodo]; i < rango[nodo + 1]; i++) {
                int e = adelante ? i : grafo.aristaInversa[i];
                int vecino = adelante ? grafo.destino[e] : grafo.origen[e];
                double nuevo = costo[nodo] + grafo.segundos[e];
                if (nuevo < costo[vecino]) {
                    costo[vecino] = nuevo;
                    cola.ponerOBajar(vecino, nuevo);
                }
            }
        }
        return costo;
    }

    @Override
    protected Heuristica heuristica(int origen, int destino) {
        int[] mejores = lasQueMasAyudan(origen, destino);
        return nodo -> {
            double falta = grafo.metrosEntre(nodo, destino) / grafo.velocidadMaxima;
            for (int r : mejores) {
                falta = Math.max(falta, estimar(r, nodo, destino));
            }
            return falta;
        };
    }

    private double estimar(int r, int nodo, int destino) {
        return Math.max(haciaReferencia[r][nodo] - haciaReferencia[r][destino],
                desdeReferencia[r][destino] - desdeReferencia[r][nodo]) - MARGEN;
    }

    /** Revisar todas en cada cruce sería lento: se usan solo las que mejor estiman este viaje. */
    private int[] lasQueMasAyudan(int origen, int destino) {
        int[] mejores = new int[activas];
        boolean[] usada = new boolean[referencias.length];
        for (int i = 0; i < activas; i++) {
            int mejor = -1;
            for (int r = 0; r < referencias.length; r++) {
                if (!usada[r] && (mejor < 0 || estimar(r, origen, destino) > estimar(mejor, origen, destino))) {
                    mejor = r;
                }
            }
            usada[mejor] = true;
            mejores[i] = mejor;
        }
        return mejores;
    }

    public double msPreparacion() {
        return msPreparacion;
    }

    public int[] referencias() {
        return referencias.clone();
    }

    /** Memoria de las tablas de tiempos, en megabytes. */
    public double megabytes() {
        return 2.0 * referencias.length * grafo.nodos * Double.BYTES / 1e6;
    }
}
