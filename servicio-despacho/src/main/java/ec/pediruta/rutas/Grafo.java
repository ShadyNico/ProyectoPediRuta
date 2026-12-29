package ec.pediruta.rutas;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

/**
 * Las calles como grafo dirigido: los nodos son cruces y las aristas, tramos de calle con su
 * tiempo de viaje. Una calle de un solo sentido tiene una arista; una de doble sentido, dos.
 *
 * Se guarda en arreglos (formato CSR): las aristas que salen del nodo n están en las
 * posiciones inicio[n] .. inicio[n+1]-1. Ocupa poco y se recorre muy rápido.
 */
public final class Grafo {

    public static final String ARCHIVO = "/calles-santo-domingo.txt.gz";
    private static final double RADIO_TIERRA_M = 6_371_000;

    final int nodos;
    final int aristas;
    final double[] lat;
    final double[] lon;
    final int[] inicio;
    final int[] origen;
    final int[] destino;
    final double[] metros;
    final double[] segundos;
    /** Las mismas aristas ordenadas por destino, para buscar hacia atrás. */
    final int[] inicioInverso;
    final int[] aristaInversa;
    /** Lo más rápido que se puede avanzar en este mapa (m/s): la heurística de A* lo necesita. */
    final double velocidadMaxima;
    private final String[] nombre;
    private final String[] forma;

    /** @param tramos cada uno: {desde, hasta, metros, segundos} */
    Grafo(double[] lat, double[] lon, List<double[]> tramos, List<String> nombres, List<String> formas) {
        this.nodos = lat.length;
        this.aristas = tramos.size();
        this.lat = lat;
        this.lon = lon;
        this.inicio = new int[nodos + 1];
        this.origen = new int[aristas];
        this.destino = new int[aristas];
        this.metros = new double[aristas];
        this.segundos = new double[aristas];
        this.nombre = new String[aristas];
        this.forma = new String[aristas];
        this.inicioInverso = new int[nodos + 1];
        this.aristaInversa = new int[aristas];

        for (double[] t : tramos) {
            inicio[(int) t[0] + 1]++;
            inicioInverso[(int) t[1] + 1]++;
        }
        for (int i = 0; i < nodos; i++) {
            inicio[i + 1] += inicio[i];
            inicioInverso[i + 1] += inicioInverso[i];
        }
        int[] libre = inicio.clone();
        double maxima = 1;
        for (int i = 0; i < aristas; i++) {
            double[] t = tramos.get(i);
            int e = libre[(int) t[0]]++;
            origen[e] = (int) t[0];
            destino[e] = (int) t[1];
            metros[e] = t[2];
            segundos[e] = t[3];
            nombre[e] = nombres.get(i);
            forma[e] = formas.get(i);
            // Con la línea recta entre los extremos: así la heurística nunca se pasa, ni por redondeo
            maxima = Math.max(maxima, metrosEntre((int) t[0], (int) t[1]) / t[3]);
        }
        this.velocidadMaxima = maxima;
        int[] libreInverso = inicioInverso.clone();
        for (int e = 0; e < aristas; e++) {
            aristaInversa[libreInverso[destino[e]]++] = e;
        }
    }

    public static Grafo cargar() {
        try (InputStream in = Grafo.class.getResourceAsStream(ARCHIVO)) {
            if (in == null) {
                throw new IllegalStateException("Falta " + ARCHIVO + ": ejecuta mapa/ExtraerCalles.java");
            }
            return leer(new BufferedReader(new InputStreamReader(new GZIPInputStream(in), StandardCharsets.UTF_8)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Grafo leer(BufferedReader r) throws IOException {
        String linea = r.readLine();
        while (linea.startsWith("#")) {
            linea = r.readLine();
        }
        String[] cuenta = linea.split("\t");
        int n = Integer.parseInt(cuenta[0]);
        int m = Integer.parseInt(cuenta[1]);
        double[] lat = new double[n];
        double[] lon = new double[n];
        for (int i = 0; i < n; i++) {
            String[] p = r.readLine().split("\t");
            lat[i] = Double.parseDouble(p[0]);
            lon[i] = Double.parseDouble(p[1]);
        }
        List<double[]> tramos = new ArrayList<>(m);
        List<String> nombres = new ArrayList<>(m);
        List<String> formas = new ArrayList<>(m);
        for (int i = 0; i < m; i++) {
            String[] p = r.readLine().split("\t", -1);
            tramos.add(new double[]{Integer.parseInt(p[0]), Integer.parseInt(p[1]),
                    Double.parseDouble(p[2]), Math.max(0.01, Double.parseDouble(p[3]))});
            nombres.add(p[4].equalsIgnoreCase("sin nombre") ? "" : p[4].intern());
            formas.add(p[5]);
        }
        return new Grafo(lat, lon, tramos, nombres, formas);
    }

    public int nodos() {
        return nodos;
    }

    public int aristas() {
        return aristas;
    }

    double metrosEntre(int a, int b) {
        return metrosEntre(lat[a], lon[a], lat[b], lon[b]);
    }

    /** Distancia en línea recta sobre la Tierra (Haversine). */
    static double metrosEntre(double lat1, double lon1, double lat2, double lon2) {
        double senLat = Math.sin(Math.toRadians(lat2 - lat1) / 2);
        double senLon = Math.sin(Math.toRadians(lon2 - lon1) / 2);
        double h = senLat * senLat
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * senLon * senLon;
        return 2 * RADIO_TIERRA_M * Math.asin(Math.sqrt(h));
    }

    /** El cruce más cercano a un punto del mapa. */
    public int nodoCercano(double latitud, double longitud) {
        double escalaLon = Math.cos(Math.toRadians(latitud));
        int mejor = 0;
        double menor = Double.MAX_VALUE;
        for (int i = 0; i < nodos; i++) {
            double dy = lat[i] - latitud;
            double dx = (lon[i] - longitud) * escalaLon;
            double d = dy * dy + dx * dx;
            if (d < menor) {
                menor = d;
                mejor = i;
            }
        }
        return mejor;
    }

    String nombre(int arista) {
        return nombre[arista];
    }

    double[] punto(int nodo) {
        return new double[]{lon[nodo], lat[nodo]};
    }

    /** Puntos [longitud, latitud] de la calle, sin el primero (es el final del tramo anterior). */
    List<double[]> forma(int arista) {
        List<double[]> puntos = new ArrayList<>();
        if (!forma[arista].isEmpty()) {
            for (String p : forma[arista].split(" ")) {
                int coma = p.indexOf(',');
                puntos.add(new double[]{Double.parseDouble(p.substring(coma + 1)), Double.parseDouble(p.substring(0, coma))});
            }
        }
        puntos.add(punto(destino[arista]));
        return puntos;
    }
}
