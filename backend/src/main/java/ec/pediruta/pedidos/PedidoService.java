package ec.pediruta.pedidos;

import ec.pediruta.comun.NoEncontradoException;
import ec.pediruta.comun.OperacionInvalidaException;
import ec.pediruta.inventario.InventarioService;
import ec.pediruta.inventario.Producto;
import ec.pediruta.mensajeria.BandejaSalida;
import ec.pediruta.mensajeria.PedidoMensaje;
import ec.pediruta.zonas.ZonaService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Slf4j
@Service
public class PedidoService {

    private final PedidoRepository pedidos;
    private final InventarioService inventario;
    private final ApplicationEventPublisher eventos;
    private final ZonaService zonas;
    private final BandejaSalida bandeja;

    public PedidoService(PedidoRepository pedidos, InventarioService inventario,
                         ApplicationEventPublisher eventos, ZonaService zonas, BandejaSalida bandeja) {
        this.pedidos = pedidos;
        this.inventario = inventario;
        this.eventos = eventos;
        this.zonas = zonas;
        this.bandeja = bandeja;
    }

    /**
     * Crea el pedido y descuenta el stock en UNA sola transacción (ACID):
     * si un producto no alcanza, se deshace todo y no queda un pedido a medias.
     *
     * Los productos se procesan ordenados por id para que dos pedidos con los
     * mismos productos los bloqueen en el mismo orden.
     */
    @Transactional
    public PedidoDto crear(CrearPedidoRequest solicitud, String autor) {
        // PostGIS decide la zona; si el punto está fuera del área de reparto, no se crea el pedido
        String zona = zonas.zonaObligatoria(solicitud.lat(), solicitud.lon());
        Pedido pedido = new Pedido(solicitud.cliente(), solicitud.direccion());
        pedido.ubicar(solicitud.lat(), solicitud.lon(), zona);
        pedido.registrarAutor(autor);
        for (Map.Entry<Long, Integer> linea : agruparPorProducto(solicitud).entrySet()) {
            Producto producto = inventario.descontar(linea.getKey(), linea.getValue());
            pedido.agregarItem(producto, linea.getValue());
        }
        Pedido guardado = pedidos.save(pedido);
        log.info("Pedido #{} creado: {} productos, total {}", guardado.getId(),
                guardado.getItems().size(), guardado.getTotal());
        return avisar(guardado);
    }

    /**
     * @param soloDe si no es null, devuelve únicamente los pedidos de ese cliente
     */
    @Transactional(readOnly = true)
    public List<PedidoDto> listar(Collection<EstadoPedido> estados, String soloDe) {
        boolean conFiltro = estados != null && !estados.isEmpty();
        if (soloDe != null) {
            return pedidos.findTop50ByCreadoPorIgnoreCaseOrderByCreadoEnDesc(soloDe).stream()
                    .filter(p -> !conFiltro || estados.contains(p.getEstado()))
                    .map(PedidoDto::de)
                    .toList();
        }
        List<Pedido> lista = conFiltro
                ? pedidos.findByEstadoInOrderByCreadoEnAsc(estados)
                : pedidos.findTop50ByOrderByCreadoEnDesc();
        return lista.stream().map(PedidoDto::de).toList();
    }

    /**
     * Si el pedido es de otro cliente responde 404 (no 403): así ni siquiera se
     * revela que ese número de pedido existe.
     */
    @Transactional(readOnly = true)
    public PedidoDto obtener(Long id, String soloDe) {
        Pedido pedido = buscar(id);
        if (soloDe != null && !pedido.esDe(soloDe)) {
            throw new NoEncontradoException("El pedido", id);
        }
        return PedidoDto.de(pedido);
    }

    /** Cambia el estado; si se cancela, devuelve el stock en la misma transacción. */
    @Transactional
    public PedidoDto cambiarEstado(Long id, EstadoPedido nuevo) {
        Pedido pedido = buscar(id);
        pedido.cambiarEstado(nuevo);
        if (nuevo == EstadoPedido.CANCELADO) {
            pedido.getItems().forEach(i -> inventario.devolver(i.getProductoId(), i.getCantidad()));
        }
        log.info("Pedido #{} ahora está {}", id, nuevo);
        return avisar(pedido);
    }

    /** Lo pide Despacho por RPC. Si ya salió con ese mismo camión, responde igual (idempotente). */
    @Transactional
    public PedidoDto salirARuta(Long id, String placa, String chofer) {
        Pedido pedido = buscar(id);
        if (pedido.getEstado() == EstadoPedido.EN_CAMINO) {
            exigirMismoCamion(pedido, placa);
            return PedidoDto.de(pedido);
        }
        pedido.cambiarEstado(EstadoPedido.EN_CAMINO);
        pedido.actualizarAsignacion(AsignacionEstado.ACEPTADA, placa, chofer);
        log.info("Pedido #{} sale con {} ({})", id, placa, chofer);
        return avisar(pedido);
    }

    @Transactional
    public PedidoDto entregar(Long id, String placa) {
        Pedido pedido = buscar(id);
        exigirMismoCamion(pedido, placa);
        if (pedido.getEstado() == EstadoPedido.ENTREGADO) {
            return PedidoDto.de(pedido);
        }
        pedido.cambiarEstado(EstadoPedido.ENTREGADO);
        log.info("Pedido #{} entregado por {}", id, placa);
        return avisar(pedido);
    }

    private static void exigirMismoCamion(Pedido pedido, String placa) {
        if (!placa.equalsIgnoreCase(pedido.getPlacaAsignada())) {
            throw new OperacionInvalidaException("El pedido " + pedido.getId() + " no está asignado al camión " + placa);
        }
    }

    /**
     * Avisa por dos caminos: el WebSocket de este servicio (al instante) y la cola para los
     * demás. El evento de la cola se guarda en esta misma transacción (ver BandejaSalida).
     */
    private PedidoDto avisar(Pedido pedido) {
        PedidoDto dto = PedidoDto.de(pedido);
        eventos.publishEvent(new PedidoCambiado(dto));
        PedidoMensaje mensaje = PedidoMensaje.de(dto);
        bandeja.guardar(mensaje.ruta(), mensaje.eventoId(), mensaje);
        return dto;
    }

    /**
     * Guarda a quién se le ofreció el pedido, para que la bodega lo vea. Solo aplica mientras
     * está LISTO: un aviso atrasado no puede cambiar un pedido que ya va en camino.
     */
    @Transactional
    public void registrarOferta(Long id, String tipo, String placa, String chofer) {
        Pedido pedido = buscar(id);
        if (pedido.getEstado() != EstadoPedido.LISTO) {
            return;
        }
        boolean cambio = switch (tipo) {
            case "OFRECIDO" -> pedido.actualizarAsignacion(AsignacionEstado.ESPERANDO_CHOFER, placa, chofer);
            case "SIN_CHOFER" -> pedido.actualizarAsignacion(AsignacionEstado.SIN_CHOFER, null, null);
            default -> false;
        };
        if (cambio) {
            eventos.publishEvent(new PedidoCambiado(PedidoDto.de(pedido)));
        }
    }

    @Transactional(readOnly = true)
    public List<PedidoDto> paraDespacho() {
        return pedidos.findByEstadoInOrderByCreadoEnAsc(List.of(EstadoPedido.LISTO, EstadoPedido.EN_CAMINO))
                .stream().map(PedidoDto::de).toList();
    }

    private Pedido buscar(Long id) {
        return pedidos.findById(id).orElseThrow(() -> new NoEncontradoException("El pedido", id));
    }

    /** Si el mismo producto viene en dos líneas, suma las cantidades. */
    private static Map<Long, Integer> agruparPorProducto(CrearPedidoRequest solicitud) {
        Map<Long, Integer> agrupado = new TreeMap<>();
        solicitud.items().forEach(l -> agrupado.merge(l.productoId(), l.cantidad(), Integer::sum));
        return agrupado;
    }
}
