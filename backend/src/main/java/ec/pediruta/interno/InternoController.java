package ec.pediruta.interno;

import ec.pediruta.comun.Auditoria;
import ec.pediruta.comun.ReintentoOptimista;
import ec.pediruta.pedidos.PedidoDto;
import ec.pediruta.pedidos.PedidoService;
import ec.pediruta.tracking.Posicion;
import ec.pediruta.tracking.TrackingService;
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
 * Lado servidor del RPC (Sprint 5): lo que otros servicios pueden pedirle a Pedidos.
 * Solo entra un token con rol SERVICIO, y el frontend no expone estas rutas.
 *
 * Aceptar y entregar van por RPC y no por cola porque necesitan respuesta inmediata:
 * el chofer no puede salir si el pedido ya no está disponible. Se pueden repetir sin
 * daño (idempotentes): si la respuesta se pierde en la red, Despacho vuelve a llamar.
 */
@RestController
@RequestMapping("/interno")
public class InternoController {

    private final PedidoService pedidos;
    private final TrackingService tracking;
    private final ReintentoOptimista reintento;

    public InternoController(PedidoService pedidos, TrackingService tracking, ReintentoOptimista reintento) {
        this.pedidos = pedidos;
        this.tracking = tracking;
        this.reintento = reintento;
    }

    /** Pedidos LISTO y EN_CAMINO: Despacho los compara con los suyos y se pone al día. */
    @GetMapping("/pedidos/para-despacho")
    public List<PedidoDto> paraDespacho() {
        return pedidos.paraDespacho();
    }

    @PostMapping("/pedidos/{id}/en-camino")
    public PedidoDto enCamino(@PathVariable Long id, @Valid @RequestBody Salida salida) {
        PedidoDto pedido = reintento.ejecutar(() -> pedidos.salirARuta(id, salida.placa(), salida.chofer()));
        Auditoria.registrar("PEDIDO_EN_CAMINO", "pedido=" + id + " placa=" + salida.placa());
        return pedido;
    }

    @PostMapping("/pedidos/{id}/entregado")
    public PedidoDto entregado(@PathVariable Long id, @Valid @RequestBody Entrega entrega) {
        PedidoDto pedido = reintento.ejecutar(() -> pedidos.entregar(id, entrega.placa()));
        Auditoria.registrar("PEDIDO_ENTREGADO", "pedido=" + id + " placa=" + entrega.placa());
        return pedido;
    }

    @GetMapping("/posiciones")
    public List<Posicion> posiciones() {
        return tracking.ultimasPosiciones();
    }

    public record Salida(@NotBlank String placa, @NotBlank String chofer) {
    }

    public record Entrega(@NotBlank String placa) {
    }
}
