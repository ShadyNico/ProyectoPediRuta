package ec.pediruta.zonas;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/zonas")
public class ZonaController {

    private final ZonaService zonas;

    public ZonaController(ZonaService zonas) {
        this.zonas = zonas;
    }

    /** Polígonos de las zonas en GeoJSON, para dibujarlos en el mapa. */
    @GetMapping
    public Map<String, Object> geoJson() {
        return zonas.comoGeoJson();
    }

    /** ¿En qué zona cae este punto? Ejemplo: /api/zonas/ubicar?lat=-0.2532&lon=-79.1718 */
    @GetMapping("/ubicar")
    public Map<String, String> ubicar(@RequestParam double lat, @RequestParam double lon) {
        return Map.of("zona", zonas.zonaObligatoria(lat, lon));
    }
}
