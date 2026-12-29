package ec.pediruta.rutas;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Experimento de la investigación: Dijkstra, A* y A* mejorado sobre los MISMOS viajes al azar.
 *
 *     java -cp servicio-despacho/target/classes ec.pediruta.rutas.ExperimentoRutas [viajes] [carpeta]
 *
 * Para que sea justo: mismo grafo, misma cola, misma semilla (42, se puede repetir igual), una
 * vuelta de calentamiento sin medir, y en cada viaje cambia qué algoritmo va primero. De cada
 * viaje se toma la mediana de 7 repeticiones. También comprueba que las tres rutas tarden lo mismo.
 */
public final class ExperimentoRutas {

    private static final int REPETICIONES = 7;
    private static final double TOLERANCIA_S = 0.001;

    private record Viaje(int origen, int destino, double lineaRectaKm) {
    }

    private record Medida(double[] revisados, double[] microseg, int distintas) {
    }

    private ExperimentoRutas() {
    }

    public static void main(String[] args) throws IOException {
        int cantidad = args.length > 0 ? Integer.parseInt(args[0]) : 1000;
        Path carpeta = Path.of(args.length > 1 ? args[1] : "docs/experimento-rutas");
        Files.createDirectories(carpeta);
        Grafo grafo = Grafo.cargar();
        List<Viaje> viajes = viajes(grafo, cantidad, 42);
        StringBuilder informe = new StringBuilder();
        linea(informe, "# Resultados del experimento de rutas%n");
        linea(informe, "Mapa: %d cruces y %d tramos de calle. Viajes: %d al azar (semilla 42), %d repeticiones.%n",
                grafo.nodos(), grafo.aristas(), cantidad, REPETICIONES);
        linea(informe, "Computadora: %s, %d núcleos, Java %s.%n", System.getProperty("os.name"),
                Runtime.getRuntime().availableProcessors(), System.getProperty("java.version"));

        AEstrellaMejorado mejorado = new AEstrellaMejorado(grafo);
        List<Buscador> algoritmos = List.of(new Dijkstra(grafo), new AEstrella(grafo), mejorado);
        Medida[] medidas = medir(algoritmos, viajes);
        guardarCsv(carpeta.resolve("viajes.csv"), algoritmos, viajes, medidas);

        linea(informe, "## Comparación general%n");
        tabla(informe, algoritmos, medidas, viajes, 0, Double.MAX_VALUE);
        linea(informe, "El A* mejorado necesita una preparación de %.0f ms al arrancar y %.1f MB de memoria.%n",
                mejorado.msPreparacion(), mejorado.megabytes());
        double[][] rangos = {{0, 3}, {3, 7}, {7, Double.MAX_VALUE}};
        String[] nombres = {"Viajes cortos (menos de 3 km en línea recta)", "Viajes medianos (3 a 7 km)",
                "Viajes largos (más de 7 km)"};
        for (int i = 0; i < rangos.length; i++) {
            linea(informe, "## %s%n", nombres[i]);
            tabla(informe, algoritmos, medidas, viajes, rangos[i][0], rangos[i][1]);
        }

        linea(informe, "## ¿Cuántos puntos de referencia conviene usar?%n");
        linea(informe, "Se probó con OTROS viajes (semilla 7), no con los de la comparación: si se ajustaran los "
                + "parámetros con los mismos datos que se reportan, el resultado saldría favorecido.%n");
        List<Viaje> calibracion = viajes(grafo, cantidad, 7);
        linea(informe, "| Referencias | Usadas por viaje | Cruces revisados (promedio) | Tiempo mediano (µs) | Preparación (ms) | Memoria (MB) |");
        linea(informe, "|---|---|---|---|---|---|");
        for (int[] c : new int[][]{{2, 2}, {4, 4}, {8, 4}, {8, 8}, {16, 4}, {16, 8}, {16, 16}, {32, 8}, {32, 32}}) {
            AEstrellaMejorado variante = new AEstrellaMejorado(grafo, c[0], c[1]);
            Medida m = medir(List.of(algoritmos.get(0), variante), calibracion)[1];
            linea(informe, "| %d | %d | %.0f | %.0f | %.0f | %.1f |", c[0], c[1], promedio(m.revisados()),
                    percentil(m.microseg(), 50), variante.msPreparacion(), variante.megabytes());
        }
        Files.writeString(carpeta.resolve("resultados.md"), informe.toString(), StandardCharsets.UTF_8);
        System.out.println(informe);

        int distintas = Arrays.stream(medidas).mapToInt(Medida::distintas).sum();
        if (distintas > 0) {
            System.out.println("ERROR: " + distintas + " rutas no coinciden con Dijkstra");
            System.exit(1);
        }
    }

    private static List<Viaje> viajes(Grafo grafo, int cantidad, long semilla) {
        Random azar = new Random(semilla);
        List<Viaje> viajes = new ArrayList<>();
        while (viajes.size() < cantidad) {
            int a = azar.nextInt(grafo.nodos);
            int b = azar.nextInt(grafo.nodos);
            double km = grafo.metrosEntre(a, b) / 1000;
            if (km > 0.3) { // más cerca no hace falta camión
                viajes.add(new Viaje(a, b, km));
            }
        }
        return viajes;
    }

    private static Medida[] medir(List<Buscador> algoritmos, List<Viaje> viajes) {
        int k = algoritmos.size();
        Medida[] medidas = new Medida[k];
        for (int i = 0; i < k; i++) {
            medidas[i] = new Medida(new double[viajes.size()], new double[viajes.size()], 0);
        }
        int[] distintas = new int[k];
        for (Viaje v : viajes) { // calentamiento: Java optimiza el código después de usarlo un rato
            algoritmos.forEach(a -> a.buscar(v.origen(), v.destino()));
        }
        double[][] tiempos = new double[k][REPETICIONES];
        for (int i = 0; i < viajes.size(); i++) {
            Viaje v = viajes.get(i);
            double[] segundos = new double[k];
            for (int rep = 0; rep < REPETICIONES; rep++) {
                for (int j = 0; j < k; j++) {
                    int turno = (j + i + rep) % k;
                    Buscador.Resultado r = algoritmos.get(turno).buscar(v.origen(), v.destino());
                    tiempos[turno][rep] = r.microseg();
                    medidas[turno].revisados()[i] = r.revisados();
                    segundos[turno] = r.encontrado() ? r.segundos() : -1;
                }
            }
            for (int j = 0; j < k; j++) {
                medidas[j].microseg()[i] = percentil(tiempos[j], 50);
                if (Math.abs(segundos[j] - segundos[0]) > TOLERANCIA_S) {
                    distintas[j]++;
                }
            }
        }
        for (int j = 0; j < k; j++) {
            medidas[j] = new Medida(medidas[j].revisados(), medidas[j].microseg(), distintas[j]);
        }
        return medidas;
    }

    private static void tabla(StringBuilder s, List<Buscador> algoritmos, Medida[] medidas, List<Viaje> viajes,
                              double desdeKm, double hastaKm) {
        int[] cuales = java.util.stream.IntStream.range(0, viajes.size())
                .filter(i -> viajes.get(i).lineaRectaKm() >= desdeKm && viajes.get(i).lineaRectaKm() < hastaKm).toArray();
        linea(s, "Viajes: %d%n", cuales.length);
        linea(s, "| Algoritmo | Cruces revisados (promedio) | Frente a Dijkstra | Tiempo mediano (µs) | Percentil 95 (µs) | Rutas distintas a Dijkstra |");
        linea(s, "|---|---|---|---|---|---|");
        double base = promedio(tomar(medidas[0].revisados(), cuales));
        for (int j = 0; j < algoritmos.size(); j++) {
            double revisados = promedio(tomar(medidas[j].revisados(), cuales));
            double[] t = tomar(medidas[j].microseg(), cuales);
            linea(s, "| %s | %.0f | %s | %.0f | %.0f | %d |", algoritmos.get(j).nombre(), revisados,
                    j == 0 ? "—" : String.format(Locale.ROOT, "%.1f %% menos", 100 * (1 - revisados / base)),
                    percentil(t, 50), percentil(t, 95), medidas[j].distintas());
        }
        s.append('\n');
    }

    private static void guardarCsv(Path archivo, List<Buscador> algoritmos, List<Viaje> viajes, Medida[] medidas)
            throws IOException {
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(archivo, StandardCharsets.UTF_8))) {
            w.print("viaje,linea_recta_km,algoritmo,cruces_revisados,microsegundos\n");
            for (int i = 0; i < viajes.size(); i++) {
                for (int j = 0; j < algoritmos.size(); j++) {
                    w.printf(Locale.ROOT, "%d,%.3f,%s,%.0f,%.1f\n", i + 1, viajes.get(i).lineaRectaKm(),
                            algoritmos.get(j).nombre(), medidas[j].revisados()[i], medidas[j].microseg()[i]);
                }
            }
        }
    }

    private static double[] tomar(double[] valores, int[] cuales) {
        return Arrays.stream(cuales).mapToDouble(i -> valores[i]).toArray();
    }

    private static double promedio(double[] v) {
        return Arrays.stream(v).average().orElse(0);
    }

    private static double percentil(double[] valores, int p) {
        if (valores.length == 0) {
            return 0;
        }
        double[] orden = valores.clone();
        Arrays.sort(orden);
        return orden[Math.min(orden.length - 1, orden.length * p / 100)];
    }

    private static void linea(StringBuilder s, String formato, Object... datos) {
        s.append(String.format(Locale.ROOT, formato, datos).replace("\r\n", "\n")).append('\n');
    }
}
