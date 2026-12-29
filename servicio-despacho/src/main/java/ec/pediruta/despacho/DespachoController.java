package ec.pediruta.despacho;

import ec.pediruta.comun.Auditoria;
import ec.pediruta.comun.ReintentoOptimista;
import ec.pediruta.seguridad.Sesion;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Respuestas del chofer a una oferta. El cuerpo siempre lleva la placa: {"placa": "PBA-1234"}.
 * Sprint 4: la placa debe ser la del token; un chofer no puede responder por otro.
 */
@RestController
@RequestMapping("/api/despachos")
public class DespachoController {

    private final DespachoService despacho;
    private final ReintentoOptimista reintento;

    public DespachoController(DespachoService despacho, ReintentoOptimista reintento) {
        this.despacho = despacho;
        this.reintento = reintento;
    }

    /** Ofertas pendientes y entregas en curso. */
    @GetMapping
    public List<DespachoDto> activos() {
        return despacho.activos();
    }

    @PostMapping("/{id}/aceptar")
    public DespachoDto aceptar(@PathVariable Long id, @Valid @RequestBody Chofer cuerpo) {
        Sesion.exigirCamionPropio(cuerpo.placa());
        return auditar("DESPACHO_ACEPTADO", reintento.ejecutar(() -> despacho.aceptar(id, cuerpo.placa())));
    }

    @PostMapping("/{id}/rechazar")
    public DespachoDto rechazar(@PathVariable Long id, @Valid @RequestBody Chofer cuerpo) {
        Sesion.exigirCamionPropio(cuerpo.placa());
        return auditar("DESPACHO_RECHAZADO", reintento.ejecutar(() -> despacho.rechazar(id, cuerpo.placa())));
    }

    @PostMapping("/{id}/entregar")
    public DespachoDto entregar(@PathVariable Long id, @Valid @RequestBody Chofer cuerpo) {
        Sesion.exigirCamionPropio(cuerpo.placa());
        return auditar("PEDIDO_ENTREGADO", reintento.ejecutar(() -> despacho.entregar(id, cuerpo.placa())));
    }

    private static DespachoDto auditar(String accion, DespachoDto d) {
        if (d != null) {
            Auditoria.registrar(accion, "despacho=" + d.id() + " pedido=" + d.pedidoId() + " placa=" + d.placa());
        }
        return d;
    }

    public record Chofer(@NotBlank String placa) {
    }
}
