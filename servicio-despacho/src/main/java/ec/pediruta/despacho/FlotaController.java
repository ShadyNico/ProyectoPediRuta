package ec.pediruta.despacho;

import ec.pediruta.comun.Auditoria;
import ec.pediruta.comun.ReintentoOptimista;
import ec.pediruta.rutas.RutaService;
import ec.pediruta.seguridad.Sesion;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Camiones y choferes. Comparte la ruta /api/camiones con CamionController
 * (posiciones GPS), pero cada uno atiende caminos distintos.
 */
@RestController
@RequestMapping("/api/camiones")
public class FlotaController {

    private final DespachoService despacho;
    private final ReintentoOptimista reintento;

    public FlotaController(DespachoService despacho, ReintentoOptimista reintento) {
        this.despacho = despacho;
        this.reintento = reintento;
    }

    @GetMapping
    public List<CamionDto> listar() {
        return despacho.camiones();
    }

    /** El chofer entra o sale de turno: {"enTurno": true} */
    @PutMapping("/{placa}/turno")
    public CamionDto cambiarTurno(@PathVariable String placa, @Valid @RequestBody Turno cuerpo) {
        Sesion.exigirCamionPropio(placa);
        CamionDto camion = reintento.ejecutar(() -> despacho.cambiarTurno(placa, cuerpo.enTurno()));
        Auditoria.registrar(cuerpo.enTurno() ? "TURNO_INICIO" : "TURNO_FIN", "placa=" + placa);
        return camion;
    }

    /** La oferta o entrega actual del camión (204 si no tiene ninguna). */
    @GetMapping("/{placa}/despacho")
    public ResponseEntity<DespachoDto> despachoActual(@PathVariable String placa) {
        Sesion.exigirCamionPropio(placa);
        return despacho.activoDe(placa.trim().toUpperCase())
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.noContent().build());
    }

    /** El camino por las calles hasta el cliente (Sprint 6). */
    @GetMapping("/{placa}/ruta")
    public RutaService.Ruta ruta(@PathVariable String placa) {
        Sesion.exigirCamionPropio(placa);
        return despacho.rutaDe(placa.trim().toUpperCase());
    }

    public record Turno(@NotNull Boolean enTurno) {
    }
}
