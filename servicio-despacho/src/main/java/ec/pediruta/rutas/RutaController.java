package ec.pediruta.rutas;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Pantalla de la investigación: compara los algoritmos en un viaje elegido en el mapa. */
@RestController
@RequestMapping("/api/rutas")
public class RutaController {

    private final RutaService rutas;

    public RutaController(RutaService rutas) {
        this.rutas = rutas;
    }

    @GetMapping("/comparar")
    public RutaService.Comparacion comparar(@RequestParam double desdeLat, @RequestParam double desdeLon,
                                            @RequestParam double hastaLat, @RequestParam double hastaLon) {
        return rutas.comparar(desdeLat, desdeLon, hastaLat, hastaLon);
    }
}
