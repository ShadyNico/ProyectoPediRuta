package ec.pediruta.zonas;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Zonas de reparto guardadas como polígonos en PostGIS.
 *
 * La pregunta clave del despacho, "¿en qué zona está este cliente?", la
 * responde la base de datos con ST_Contains (¿el polígono contiene al punto?).
 * El índice GIST hace que la búsqueda sea rápida aunque haya muchas zonas.
 *
 * Se usa SQL directo (JdbcTemplate) en lugar de JPA para no agregar dependencias:
 * así se ve claramente la consulta espacial.
 */
@Slf4j
@Service
public class ZonaService {

    /** Zonas iniciales: franjas norte-sur de la ciudad (longitud latitud, en grados). */
    private static final List<String[]> ZONAS_INICIALES = List.of(
            new String[]{"Norte", "#3B6FB6",
                    "POLYGON((-79.25 -0.245, -79.10 -0.245, -79.10 -0.18, -79.25 -0.18, -79.25 -0.245))"},
            new String[]{"Centro", "#8E5BC7",
                    "POLYGON((-79.25 -0.265, -79.10 -0.265, -79.10 -0.245, -79.25 -0.245, -79.25 -0.265))"},
            new String[]{"Sur", "#2F9E5B",
                    "POLYGON((-79.25 -0.33, -79.10 -0.33, -79.10 -0.265, -79.25 -0.265, -79.25 -0.33))"});

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public ZonaService(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @PostConstruct
    void prepararTabla() {
        try {
            jdbc.execute("""
                    CREATE TABLE IF NOT EXISTS zona (
                        id     SERIAL PRIMARY KEY,
                        nombre VARCHAR(40) NOT NULL UNIQUE,
                        color  VARCHAR(9)  NOT NULL,
                        geom   geometry(Polygon, 4326) NOT NULL
                    )""");
            jdbc.execute("CREATE INDEX IF NOT EXISTS zona_geom_idx ON zona USING GIST (geom)");
            Integer cantidad = jdbc.queryForObject("SELECT COUNT(*) FROM zona", Integer.class);
            if (cantidad != null && cantidad == 0) {
                for (String[] z : ZONAS_INICIALES) {
                    jdbc.update("INSERT INTO zona (nombre, color, geom) VALUES (?, ?, ST_GeomFromText(?, 4326))",
                            z[0], z[1], z[2]);
                }
                log.info("Zonas de reparto iniciales creadas: Norte, Centro y Sur");
            }
        } catch (DataAccessException e) {
            log.warn("No se pudo preparar la tabla de zonas: {}", e.getMostSpecificCause().getMessage());
        }
    }

    /** Nombre de la zona que contiene el punto, o vacío si está fuera de todas. */
    public Optional<String> zonaDe(double lat, double lon) {
        List<String> encontradas = jdbc.queryForList("""
                SELECT nombre FROM zona
                WHERE ST_Contains(geom, ST_SetSRID(ST_MakePoint(?, ?), 4326))
                ORDER BY id LIMIT 1""", String.class, lon, lat); // PostGIS usa (longitud, latitud)
        return encontradas.stream().findFirst();
    }

    public String zonaObligatoria(double lat, double lon) {
        return zonaDe(lat, lon).orElseThrow(FueraDeZonaException::new);
    }

    /** Todas las zonas como GeoJSON, el formato que entiende el mapa. */
    public Map<String, Object> comoGeoJson() {
        List<Map<String, Object>> features = new ArrayList<>();
        jdbc.query("SELECT id, nombre, color, ST_AsGeoJSON(geom) AS geometria FROM zona ORDER BY id", fila -> {
            Map<String, Object> propiedades = new LinkedHashMap<>();
            propiedades.put("id", fila.getInt("id"));
            propiedades.put("nombre", fila.getString("nombre"));
            propiedades.put("color", fila.getString("color"));
            Map<String, Object> feature = new LinkedHashMap<>();
            feature.put("type", "Feature");
            feature.put("properties", propiedades);
            try {
                feature.put("geometry", json.readTree(fila.getString("geometria")));
            } catch (Exception e) {
                throw new IllegalStateException("Geometría inválida en la zona " + fila.getString("nombre"), e);
            }
            features.add(feature);
        });
        return Map.of("type", "FeatureCollection", "features", features);
    }
}
