import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPOutputStream;
import java.util.zip.Inflater;

/**
 * PediRuta - Saca las calles de Santo Domingo del archivo de OpenStreetMap (Sprint 6).
 *
 * Lee mapa/data/sources/ecuador.osm.pbf (lo descargo generar-mapa.ps1) y escribe un grafo
 * pequeño: los cruces son nodos y los tramos de calle son aristas con metros y segundos.
 * Se ejecuta una sola vez; el resultado se sube a GitHub, asi que el grupo no la necesita.
 *
 *     java -Xmx1g mapa/ExtraerCalles.java
 *
 * No usa librerias: el formato PBF se lee a mano (bloques zlib con mensajes protobuf).
 * Datos: (c) colaboradores de OpenStreetMap, licencia ODbL.
 */
public class ExtraerCalles {

    // El mismo recuadro del mapa (generar-mapa.ps1)
    static final double OESTE = -79.25, SUR = -0.33, ESTE = -79.10, NORTE = -0.18;

    /** Velocidad media estimada de un camion de reparto (km/h) segun el tipo de via. */
    static final Map<String, Integer> VELOCIDAD = Map.ofEntries(
            Map.entry("motorway", 70), Map.entry("motorway_link", 40),
            Map.entry("trunk", 60), Map.entry("trunk_link", 35),
            Map.entry("primary", 45), Map.entry("primary_link", 30),
            Map.entry("secondary", 40), Map.entry("secondary_link", 30),
            Map.entry("tertiary", 35), Map.entry("tertiary_link", 25),
            Map.entry("unclassified", 30), Map.entry("residential", 25),
            Map.entry("living_street", 15), Map.entry("service", 15));

    record Via(long[] nodos, int kmh, int sentido, String nombre) { } // sentido: 0 doble, 1 ida, -1 vuelta

    static final Map<Long, double[]> puntos = new HashMap<>();
    static final List<Via> vias = new ArrayList<>();

    public static void main(String[] args) throws Exception {
        File origen = new File(args.length > 0 ? args[0] : "mapa/data/sources/ecuador.osm.pbf");
        File destino = new File(args.length > 1 ? args[1]
                : "servicio-despacho/src/main/resources/calles-santo-domingo.txt.gz");
        System.out.println("Leyendo " + origen + " ...");
        leer(origen);
        System.out.printf("Puntos dentro del recuadro: %d. Vias para vehiculos: %d%n", puntos.size(), vias.size());
        construir(destino);
    }

    // ------------------------------------------------------------------ grafo

    record Arista(int desde, int hasta, double metros, double segundos, String nombre, List<double[]> forma) { }

    static void construir(File destino) throws Exception {
        // Un punto es nodo si es extremo de una via o si lo comparten dos vias (un cruce)
        Map<Long, Integer> usos = new HashMap<>();
        List<Via> tramos = new ArrayList<>();
        for (Via v : vias) { // se corta la via donde sale del recuadro
            int inicio = -1;
            for (int i = 0; i <= v.nodos().length; i++) {
                boolean dentro = i < v.nodos().length && puntos.containsKey(v.nodos()[i]);
                if (dentro && inicio < 0) {
                    inicio = i;
                } else if (!dentro && inicio >= 0) {
                    if (i - inicio >= 2) {
                        tramos.add(new Via(Arrays.copyOfRange(v.nodos(), inicio, i), v.kmh(), v.sentido(), v.nombre()));
                    }
                    inicio = -1;
                }
            }
        }
        for (Via v : tramos) {
            for (long n : v.nodos()) {
                usos.merge(n, 1, Integer::sum);
            }
            usos.merge(v.nodos()[0], 1, Integer::sum);
            usos.merge(v.nodos()[v.nodos().length - 1], 1, Integer::sum);
        }
        Map<Long, Integer> indice = new HashMap<>();
        List<double[]> nodos = new ArrayList<>();
        List<Arista> aristas = new ArrayList<>();
        for (Via v : tramos) {
            int previo = 0;
            for (int i = 1; i < v.nodos().length; i++) {
                if (usos.get(v.nodos()[i]) < 2) {
                    continue;
                }
                List<double[]> forma = new ArrayList<>();
                double metros = 0;
                for (int k = previo; k <= i; k++) {
                    double[] p = puntos.get(v.nodos()[k]);
                    if (!forma.isEmpty()) {
                        metros += metros(forma.get(forma.size() - 1), p);
                    }
                    forma.add(p);
                }
                int a = nodo(v.nodos()[previo], indice, nodos);
                int b = nodo(v.nodos()[i], indice, nodos);
                double segundos = metros / (v.kmh() / 3.6);
                if (v.sentido() >= 0) {
                    aristas.add(new Arista(a, b, metros, segundos, v.nombre(), forma));
                }
                if (v.sentido() <= 0) {
                    List<double[]> reves = new ArrayList<>(forma);
                    java.util.Collections.reverse(reves);
                    aristas.add(new Arista(b, a, metros, segundos, v.nombre(), reves));
                }
                previo = i;
            }
        }
        boolean[] queda = componentePrincipal(nodos.size(), aristas);
        int[] nuevo = new int[nodos.size()];
        int n = 0;
        for (int i = 0; i < nuevo.length; i++) {
            nuevo[i] = queda[i] ? n++ : -1;
        }
        List<Arista> finales = aristas.stream()
                .filter(e -> queda[e.desde()] && queda[e.hasta()] && e.desde() != e.hasta()).toList();
        destino.getParentFile().mkdirs();
        try (PrintWriter w = new PrintWriter(new OutputStreamWriter(
                new GZIPOutputStream(new FileOutputStream(destino)), StandardCharsets.UTF_8))) {
            w.print("# Calles de Santo Domingo. Datos (c) colaboradores de OpenStreetMap, ODbL\n");
            w.print(n + "\t" + finales.size() + "\n");
            for (int i = 0; i < nuevo.length; i++) {
                if (queda[i]) {
                    w.printf(Locale.ROOT, "%.6f\t%.6f\n", nodos.get(i)[0], nodos.get(i)[1]);
                }
            }
            for (Arista e : finales) {
                StringBuilder forma = new StringBuilder();
                for (int k = 1; k < e.forma().size() - 1; k++) { // los extremos ya son nodos
                    forma.append(k > 1 ? " " : "").append(String.format(Locale.ROOT, "%.6f,%.6f",
                            e.forma().get(k)[0], e.forma().get(k)[1]));
                }
                w.printf(Locale.ROOT, "%d\t%d\t%.2f\t%.3f\t%s\t%s\n", nuevo[e.desde()], nuevo[e.hasta()],
                        e.metros(), e.segundos(), e.nombre(), forma);
            }
        }
        System.out.printf(Locale.ROOT, "Grafo: %d cruces y %d tramos (se descartaron %d cruces aislados). %d KB en %s%n",
                n, finales.size(), nuevo.length - n, destino.length() / 1024, destino);
    }

    static int nodo(long osm, Map<Long, Integer> indice, List<double[]> nodos) {
        return indice.computeIfAbsent(osm, k -> {
            nodos.add(puntos.get(osm));
            return nodos.size() - 1;
        });
    }

    /**
     * Solo se guardan los cruces desde los que se puede ir y volver a todos los demas:
     * asi siempre existe una ruta. Son los alcanzables desde el nodo mas conectado, en los dos sentidos.
     */
    static boolean[] componentePrincipal(int n, List<Arista> aristas) {
        List<List<Integer>> ida = new ArrayList<>(), vuelta = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            ida.add(new ArrayList<>());
            vuelta.add(new ArrayList<>());
        }
        for (Arista e : aristas) {
            ida.get(e.desde()).add(e.hasta());
            vuelta.get(e.hasta()).add(e.desde());
        }
        boolean[] mejor = new boolean[n];
        boolean[] probado = new boolean[n];
        int tamano = 0;
        for (int s = 0; s < n && tamano < n / 2; s++) {
            if (probado[s]) {
                continue;
            }
            boolean[] a = alcanza(s, ida), b = alcanza(s, vuelta);
            int cuenta = 0;
            for (int i = 0; i < n; i++) {
                a[i] &= b[i];
                if (a[i]) {
                    cuenta++;
                    probado[i] = true;
                }
            }
            if (cuenta > tamano) {
                tamano = cuenta;
                mejor = a;
            }
        }
        return mejor;
    }

    static boolean[] alcanza(int inicio, List<List<Integer>> vecinos) {
        boolean[] visto = new boolean[vecinos.size()];
        ArrayDeque<Integer> cola = new ArrayDeque<>(List.of(inicio));
        visto[inicio] = true;
        while (!cola.isEmpty()) {
            for (int v : vecinos.get(cola.poll())) {
                if (!visto[v]) {
                    visto[v] = true;
                    cola.add(v);
                }
            }
        }
        return visto;
    }

    static double metros(double[] a, double[] b) {
        double dLat = Math.toRadians(b[0] - a[0]), dLon = Math.toRadians(b[1] - a[1]);
        double h = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(a[0])) * Math.cos(Math.toRadians(b[0])) * Math.pow(Math.sin(dLon / 2), 2);
        return 2 * 6_371_000 * Math.asin(Math.sqrt(h));
    }

    // ------------------------------------------------------------------ lectura del formato PBF

    /** Lector minimo de protobuf sobre un arreglo de bytes. */
    static final class Proto {
        final byte[] b;
        int pos;
        final int fin;

        Proto(byte[] b, int pos, int fin) {
            this.b = b;
            this.pos = pos;
            this.fin = fin;
        }

        boolean quedan() {
            return pos < fin;
        }

        long varint() {
            long r = 0;
            for (int d = 0; ; d += 7) {
                byte x = b[pos++];
                r |= (long) (x & 0x7f) << d;
                if (x >= 0) {
                    return r;
                }
            }
        }

        long zigzag() {
            long v = varint();
            return (v >>> 1) ^ -(v & 1);
        }

        Proto sub() {
            int n = (int) varint();
            Proto p = new Proto(b, pos, pos + n);
            pos += n;
            return p;
        }

        void saltar(int tipo) {
            switch (tipo) {
                case 0 -> varint();
                case 1 -> pos += 8;
                case 2 -> {
                    int n = (int) varint(); // primero leer: varint() tambien mueve pos
                    pos += n;
                }
                case 5 -> pos += 4;
                default -> throw new IllegalStateException("Tipo protobuf " + tipo);
            }
        }

        String texto() {
            return new String(b, pos, fin - pos, StandardCharsets.UTF_8);
        }
    }

    static void leer(File archivo) throws Exception {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(archivo), 1 << 20))) {
            while (true) {
                int largo;
                try {
                    largo = in.readInt();
                } catch (EOFException e) {
                    return;
                }
                byte[] cabecera = in.readNBytes(largo);
                Proto h = new Proto(cabecera, 0, largo);
                String tipo = "";
                int datos = 0;
                while (h.quedan()) {
                    int t = (int) h.varint();
                    switch (t >>> 3) {
                        case 1 -> tipo = tomarTexto(h);
                        case 3 -> datos = (int) h.varint();
                        default -> h.saltar(t & 7);
                    }
                }
                byte[] blob = in.readNBytes(datos);
                if (tipo.equals("OSMData")) {
                    bloque(descomprimir(blob));
                }
            }
        }
    }

    static String tomarTexto(Proto p) {
        return p.sub().texto();
    }

    static byte[] descomprimir(byte[] blob) throws Exception {
        Proto p = new Proto(blob, 0, blob.length);
        while (p.quedan()) {
            int t = (int) p.varint();
            if (t >>> 3 == 1) {
                Proto s = p.sub();
                return Arrays.copyOfRange(blob, s.pos, s.fin);
            } else if (t >>> 3 == 3) {
                Proto s = p.sub();
                Inflater inf = new Inflater();
                inf.setInput(blob, s.pos, s.fin - s.pos);
                ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 20);
                byte[] buf = new byte[1 << 16];
                while (!inf.finished()) {
                    int n = inf.inflate(buf);
                    if (n == 0 && inf.needsInput()) {
                        throw new IllegalStateException("Bloque incompleto: vuelve a descargar el archivo");
                    }
                    out.write(buf, 0, n);
                }
                inf.end();
                return out.toByteArray();
            }
            p.saltar(t & 7);
        }
        throw new IllegalStateException("Compresion no soportada");
    }

    static void bloque(byte[] b) {
        Proto p = new Proto(b, 0, b.length);
        List<String> textos = new ArrayList<>();
        List<Proto> grupos = new ArrayList<>();
        long grano = 100, desLat = 0, desLon = 0;
        while (p.quedan()) {
            int t = (int) p.varint();
            switch (t >>> 3) {
                case 1 -> {
                    Proto s = p.sub();
                    while (s.quedan()) {
                        s.varint();
                        textos.add(tomarTexto(s));
                    }
                }
                case 2 -> grupos.add(p.sub());
                case 17 -> grano = p.varint();
                case 19 -> desLat = p.varint();
                case 20 -> desLon = p.varint();
                default -> p.saltar(t & 7);
            }
        }
        for (Proto g : grupos) {
            while (g.quedan()) {
                int t = (int) g.varint();
                switch (t >>> 3) {
                    case 2 -> densos(g.sub(), grano, desLat, desLon);
                    case 3 -> via(g.sub(), textos);
                    default -> g.saltar(t & 7);
                }
            }
        }
    }

    static void densos(Proto p, long grano, long desLat, long desLon) {
        Proto ids = null, lats = null, lons = null;
        while (p.quedan()) {
            int t = (int) p.varint();
            switch (t >>> 3) {
                case 1 -> ids = p.sub();
                case 8 -> lats = p.sub();
                case 9 -> lons = p.sub();
                default -> p.saltar(t & 7);
            }
        }
        long id = 0, lat = 0, lon = 0;
        while (ids != null && ids.quedan()) {
            id += ids.zigzag();
            lat += lats.zigzag();
            lon += lons.zigzag();
            double y = 1e-9 * (desLat + grano * lat), x = 1e-9 * (desLon + grano * lon);
            if (y >= SUR && y <= NORTE && x >= OESTE && x <= ESTE) {
                puntos.put(id, new double[]{y, x});
            }
        }
    }

    static void via(Proto p, List<String> textos) {
        List<Integer> claves = new ArrayList<>(), valores = new ArrayList<>();
        List<Long> refs = new ArrayList<>();
        while (p.quedan()) {
            int t = (int) p.varint();
            switch (t >>> 3) {
                case 2 -> enteros(p.sub(), claves);
                case 3 -> enteros(p.sub(), valores);
                case 8 -> {
                    Proto s = p.sub();
                    long r = 0;
                    while (s.quedan()) {
                        r += s.zigzag();
                        refs.add(r);
                    }
                }
                default -> p.saltar(t & 7);
            }
        }
        if (refs.stream().noneMatch(puntos::containsKey)) {
            return;
        }
        Map<String, String> tags = new HashMap<>();
        for (int i = 0; i < claves.size(); i++) {
            tags.put(textos.get(claves.get(i)), textos.get(valores.get(i)));
        }
        Integer kmh = VELOCIDAD.get(tags.getOrDefault("highway", ""));
        if (kmh == null || prohibida(tags)) {
            return;
        }
        String limite = tags.getOrDefault("maxspeed", "");
        if (limite.matches("\\d+")) {
            kmh = Math.min(kmh, Math.max(10, Integer.parseInt(limite)));
        }
        String unSentido = tags.getOrDefault("oneway", "");
        String cruce = tags.getOrDefault("junction", "");
        int sentido = switch (unSentido) {
            case "yes", "true", "1" -> 1;
            case "-1", "reverse" -> -1;
            case "no" -> 0;
            default -> cruce.equals("roundabout") || cruce.equals("circular")
                    || tags.get("highway").equals("motorway") ? 1 : 0;
        };
        String nombre = tags.getOrDefault("name", tags.getOrDefault("ref", "")).replaceAll("\\s+", " ").trim();
        vias.add(new Via(refs.stream().mapToLong(Long::longValue).toArray(), kmh, sentido, nombre));
    }

    static boolean prohibida(Map<String, String> tags) {
        for (String clave : List.of("access", "vehicle", "motor_vehicle")) {
            String v = tags.getOrDefault(clave, "");
            if (v.equals("no") || v.equals("private")) {
                return true;
            }
        }
        return tags.getOrDefault("area", "").equals("yes");
    }

    static void enteros(Proto s, List<Integer> destino) {
        while (s.quedan()) {
            destino.add((int) s.varint());
        }
    }
}
