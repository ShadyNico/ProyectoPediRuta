package ec.pediruta.despacho;

/** Distancia en línea recta sobre la Tierra (fórmula de Haversine). La misma se usará como heurística de A*. */
public final class Distancia {

    private static final double RADIO_TIERRA_KM = 6371.0;

    private Distancia() {
    }

    public static double km(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double h = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * RADIO_TIERRA_KM * Math.asin(Math.sqrt(h));
    }
}
