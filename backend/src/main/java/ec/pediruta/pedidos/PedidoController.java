package ec.pediruta.pedidos;

import ec.pediruta.comun.Auditoria;
import ec.pediruta.comun.OperacionInvalidaException;
import ec.pediruta.comun.ReintentoOptimista;
import ec.pediruta.seguridad.Sesion;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Quién puede llamar a cada método lo decide ConfiguracionSeguridad (por rol).
 * Aquí se aplica la regla fina: un cliente solo ve sus propios pedidos.
 */
@RestController
@RequestMapping("/api/pedidos")
public class PedidoController {

    private final PedidoService servicio;
    private final ReintentoOptimista reintento;

    public PedidoController(PedidoService servicio, ReintentoOptimista reintento) {
        this.servicio = servicio;
        this.reintento = reintento;
    }

    /** El cliente confirma su pedido. Responde 201, o 409 si no hay stock. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PedidoDto crear(@Valid @RequestBody CrearPedidoRequest solicitud) {
        String autor = Sesion.actual().usuario();
        PedidoDto creado = reintento.ejecutar(() -> servicio.crear(solicitud, autor));
        Auditoria.registrar("PEDIDO_CREADO", "pedido=" + creado.id() + " total=" + creado.total()
                + " zona=" + creado.zona());
        return creado;
    }

    /** Ejemplo: /api/pedidos?estado=PENDIENTE,PREPARANDO (sin filtro: los últimos 50). */
    @GetMapping
    public List<PedidoDto> listar(@RequestParam(name = "estado", required = false) List<EstadoPedido> estados) {
        return servicio.listar(estados, Sesion.soloDelCliente());
    }

    @GetMapping("/{id}")
    public PedidoDto obtener(@PathVariable Long id) {
        return servicio.obtener(id, Sesion.soloDelCliente());
    }

    /** La bodega avanza el pedido: PREPARANDO, LISTO o CANCELADO. */
    @PatchMapping("/{id}/estado")
    public PedidoDto cambiarEstado(@PathVariable Long id, @Valid @RequestBody CambiarEstado cuerpo) {
        if (cuerpo.estado() == EstadoPedido.EN_CAMINO || cuerpo.estado() == EstadoPedido.ENTREGADO) {
            // Eso lo decide el chofer, a través del servicio de Despacho
            throw new OperacionInvalidaException("Solo el chofer puede marcar el pedido como " + cuerpo.estado());
        }
        PedidoDto cambiado = reintento.ejecutar(() -> servicio.cambiarEstado(id, cuerpo.estado()));
        Auditoria.registrar("PEDIDO_ESTADO", "pedido=" + id + " estado=" + cuerpo.estado());
        return cambiado;
    }

    public record CambiarEstado(@NotNull EstadoPedido estado) {
    }
}
