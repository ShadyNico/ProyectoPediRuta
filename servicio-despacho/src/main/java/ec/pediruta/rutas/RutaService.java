package ec.pediruta.rutas;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Calcula rutas por las calles de Santo Domingo. El grafo se carga una vez y vive en memoria:
 * no cambia, así que muchos hilos pueden leerlo a la vez sin bloqueos.
 */
@Slf4j
@Service
public class RutaService {

    /** Si el punto está más lejos que esto de cualquier calle, no se puede llegar en camión. */
    private static final double MAX_METROS_A_LA_CALLE = 1000;
    private static final int REPETICIONES = 15;

    private Grafo grafo;
    private AEstrellaMejorado mejorado;
    private List<Buscador> algoritmos;

    @PostConstruct
    void cargar() {
        grafo = Grafo.cargar();
        mejorado = new AEstrellaMejorado(grafo);
        algoritmos = List.of(new Dijkstra(grafo), new AEstrella(grafo), mejorado);
        log.info("Calles cargadas: {} cruces y {} tramos. Puntos de referencia listos en {} ms",
                grafo.nodos(), grafo.aristas(), Math.round(mejorado.msPreparacion()));
    }

    /** La ruta más rápida, con el algoritmo mejorado (es el que usa el sistema). */
    public Ruta ruta(double desdeLat, double desdeLon, double hastaLat, double hastaLon) {
        Buscador.Resultado r = mejorado.buscar(cruce(desdeLat, desdeLon), cruce(hastaLat, hastaLon));
        exigirEncontrada(r);
        return new Ruta(r.metros(), r.segundos(), linea(r, desdeLat, desdeLon), calles(r));
    }

    /** Los tres algoritmos sobre el mismo viaje, con lo que revisó cada uno para dibujarlo. */
    public Comparacion comparar(double desdeLat, double desdeLon, double hastaLat, double hastaLon) {
        int origen = cruce(desdeLat, desdeLon);
        int destino = cruce(hastaLat, hastaLon);
        List<Medicion> mediciones = new ArrayList<>();
        Buscador.Resultado ultima = null;
        for (Buscador algoritmo : algoritmos) {
            double[] tiempos = new double[REPETICIONES];
            for (int i = 0; i < REPETICIONES; i++) {
                tiempos[i] = algoritmo.buscar(origen, destino).microseg();
            }
            Arrays.sort(tiempos);
            ultima = algoritmo.buscar(origen, destino, true);
            exigirEncontrada(ultima);
            mediciones.add(new Medicion(ultima.algoritmo(), ultima.segundos(), ultima.metros(), ultima.revisados(),
                    tiempos[REPETICIONES / 2], ultima.nodosVistos().stream().map(grafo::punto).toList()));
        }
        return new Comparacion(grafo.nodos(), mediciones,
                new Ruta(ultima.metros(), ultima.segundos(), linea(ultima, desdeLat, desdeLon), calles(ultima)),
                Arrays.stream(mejorado.referencias()).mapToObj(grafo::punto).toList());
    }

    private int cruce(double lat, double lon) {
        int nodo = grafo.nodoCercano(lat, lon);
        if (Double.isNaN(lat) || Double.isNaN(lon)
                || Grafo.metrosEntre(lat, lon, grafo.lat[nodo], grafo.lon[nodo]) > MAX_METROS_A_LA_CALLE) {
            throw new RutaNoDisponibleException("Ese punto está lejos de las calles de Santo Domingo");
        }
        return nodo;
    }

    private static void exigirEncontrada(Buscador.Resultado r) {
        if (!r.encontrado()) {
            throw new RutaNoDisponibleException("No hay una ruta entre esos dos puntos");
        }
    }

    private List<double[]> linea(Buscador.Resultado r, double lat, double lon) {
        List<double[]> puntos = new ArrayList<>();
        puntos.add(r.aristas().length == 0 ? new double[]{lon, lat} : grafo.punto(grafo.origen[r.aristas()[0]]));
        for (int e : r.aristas()) {
            puntos.addAll(grafo.forma(e));
        }
        return puntos;
    }

    /** Las calles por las que pasa, uniendo tramos seguidos de la misma calle. */
    private List<Calle> calles(Buscador.Resultado r) {
        List<Calle> calles = new ArrayList<>();
        for (int e : r.aristas()) {
            String nombre = grafo.nombre(e).isEmpty() ? "Calle sin nombre" : grafo.nombre(e);
            Calle anterior = calles.isEmpty() ? null : calles.get(calles.size() - 1);
            if (anterior != null && anterior.nombre().equals(nombre)) {
                calles.set(calles.size() - 1, new Calle(nombre, anterior.metros() + grafo.metros[e]));
            } else {
                calles.add(new Calle(nombre, grafo.metros[e]));
            }
        }
        return calles;
    }

    /** @param linea puntos [longitud, latitud], como los pide el mapa */
    public record Ruta(double metros, double segundos, List<double[]> linea, List<Calle> calles) {
    }

    public record Calle(String nombre, double metros) {
    }

    public record Medicion(String algoritmo, double segundos, double metros, int revisados, double microseg,
                           List<double[]> vistos) {
    }

    public record Comparacion(int crucesDelMapa, List<Medicion> algoritmos, Ruta ruta, List<double[]> referencias) {
    }
}
