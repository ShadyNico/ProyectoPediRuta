package ec.pediruta.despacho;

import ec.pediruta.comun.NoEncontradoException;
import ec.pediruta.mensajeria.BandejaSalida;
import ec.pediruta.mensajeria.DespachoMensaje;
import ec.pediruta.remoto.ClientePedidos;
import ec.pediruta.remoto.PedidoRemoto;
import ec.pediruta.remoto.PedidosRpc;
import ec.pediruta.rutas.RutaNoDisponibleException;
import ec.pediruta.rutas.RutaService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Asigna pedidos listos a camiones y lleva el ciclo de la oferta:
 *
 *   Pedido LISTO (llega por la cola) ─► se elige camión (Strategy) ─► OFERTA al chofer (60 s)
 *        ├─ acepta  ─► RPC a Pedidos: EN_CAMINO ─► entrega ─► camión LIBRE ─► atiende la cola
 *        ├─ rechaza ─► se ofrece a otro camión
 *        └─ no responde en 60 s ─► igual que rechazar (lo detecta VigilanteOfertas)
 *   Si no hay camión libre ─► SIN_CHOFER: espera en cola (FIFO) hasta que se libere uno.
 *
 * Sprint 5: es un servicio aparte. Ya no toca las tablas de Pedidos: le pregunta por RPC y
 * le cuenta lo que pasa por la cola.
 */
@Slf4j
@Service
public class DespachoService {

    static final Duration TIEMPO_PARA_RESPONDER = Duration.ofSeconds(60);
    /** Tiempo durante el cual no se vuelve a ofrecer el pedido al camión que lo rechazó. */
    static final Duration NO_REPETIR_OFERTA = Duration.ofMinutes(5);

    private static final double BODEGA_LAT = -0.2560;
    private static final double BODEGA_LON = -79.1680;

    private static final List<EstadoDespacho> ACTIVOS = List.of(EstadoDespacho.OFRECIDO, EstadoDespacho.ACEPTADO);
    private static final List<EstadoDespacho> NO_RESPONDIDOS = List.of(EstadoDespacho.RECHAZADO, EstadoDespacho.EXPIRADO);
    private static final List<EstadoReparto> EN_ESPERA = List.of(EstadoReparto.POR_ASIGNAR, EstadoReparto.SIN_CHOFER);

    private final CamionRepository camiones;
    private final DespachoRepository despachos;
    private final PedidoRepartoRepository pedidos;
    private final EstrategiaAsignacion estrategia;
    private final PedidosRpc rpc;
    private final BandejaSalida bandeja;
    private final RutaService rutas;

    public DespachoService(CamionRepository camiones, DespachoRepository despachos, PedidoRepartoRepository pedidos,
                           EstrategiaAsignacion estrategia, PedidosRpc rpc, BandejaSalida bandeja,
                           RutaService rutas) {
        this.camiones = camiones;
        this.despachos = despachos;
        this.pedidos = pedidos;
        this.estrategia = estrategia;
        this.rpc = rpc;
        this.bandeja = bandeja;
        this.rutas = rutas;
    }

    // ------------------------------------------------------------------ pedidos que llegan

    /**
     * Recibe un pedido desde la cola o desde la conciliación. Recibirlo dos veces no crea
     * dos ofertas: si ya se conoce y ya tiene oferta, no se hace nada (idempotente).
     */
    @Transactional
    public void recibir(PedidoRemoto remoto) {
        PedidoReparto pedido = pedidos.findById(remoto.id()).orElse(null);
        if ("LISTO".equals(remoto.estado())) {
            if (pedido == null) {
                pedido = pedidos.save(new PedidoReparto(remoto));
                intentarAsignar(pedido);
            }
        } else if ("EN_CAMINO".equals(remoto.estado()) && (pedido == null || !pedido.yaSalio())) {
            registrarSalida(pedido, remoto);
        }
    }

    /**
     * Pedidos dice que ya va en camino y aquí no consta: la respuesta del RPC se perdió, o el
     * pedido es de antes de separar los servicios. Manda lo que dice Pedidos.
     */
    private void registrarSalida(PedidoReparto conocido, PedidoRemoto remoto) {
        Camion camion = remoto.placaAsignada() == null ? null
                : camiones.findByPlaca(remoto.placaAsignada().toUpperCase()).orElse(null);
        if (camion == null) {
            return;
        }
        OffsetDateTime ahora = OffsetDateTime.now();
        Despacho activo = despachos.findFirstByPedidoIdAndEstadoInOrderByIdDesc(remoto.id(), ACTIVOS).orElse(null);
        if (activo != null && !activo.getCamion().getPlaca().equals(camion.getPlaca())) {
            activo.expirar(ahora); // se había ofrecido a otro camión por error
            activo.getCamion().liberar();
            avisar(activo);
            activo = null;
        }
        if (activo == null) {
            if (camion.getEstado() != EstadoCamion.LIBRE) {
                return; // está ocupado con otro: se revisa en la próxima conciliación
            }
            PedidoReparto pedido = conocido != null ? conocido : pedidos.save(new PedidoReparto(remoto));
            activo = despachos.save(new Despacho(pedido, camion, ahora, TIEMPO_PARA_RESPONDER));
        }
        activo.confirmarSalida(ahora);
        camion.salirARuta();
        activo.getPedido().pasarA(EstadoReparto.EN_CAMINO);
        log.info("Pedido #{} ya iba en camino con {}: se registra aquí", remoto.id(), camion.getPlaca());
        avisar(activo);
    }

    // ------------------------------------------------------------------ asignación

    private void intentarAsignar(PedidoReparto pedido) {
        if (!pedido.esperaChofer()) {
            return;
        }
        OffsetDateTime ahora = OffsetDateTime.now();
        Set<Long> excluidos = despachos.camionesQueNoRespondieron(
                pedido.getId(), NO_RESPONDIDOS, ahora.minus(NO_REPETIR_OFERTA));

        List<Camion> libres = camiones.findByEnTurnoTrueAndEstado(EstadoCamion.LIBRE).stream()
                .filter(c -> !excluidos.contains(c.getId()))
                .filter(c -> c.alcanzaPara(pedido.getPesoKg()))
                .toList();
        // Solo se piden las posiciones por RPC si hay a quién comparar
        Map<String, ClientePedidos.PosicionRemota> posiciones = libres.size() > 1 ? rpc.posiciones() : Map.of();
        List<EstrategiaAsignacion.Candidato> candidatos = libres.stream()
                .map(c -> new EstrategiaAsignacion.Candidato(c, entregasHoy(c),
                        distanciaKm(posiciones.get(c.getPlaca()), pedido),
                        minutosRuta(posiciones.get(c.getPlaca()), pedido)))
                .toList();

        Optional<Camion> elegido = estrategia.elegir(
                new EstrategiaAsignacion.Solicitud(pedido.getZona(), pedido.getPesoKg()), candidatos);

        if (elegido.isEmpty()) {
            if (pedido.pasarA(EstadoReparto.SIN_CHOFER)) {
                log.info("Pedido #{} sin camión disponible: queda en espera", pedido.getId());
                publicar(DespachoMensaje.sinChofer(pedido.getId()));
            }
            return;
        }

        Camion camion = elegido.get();
        camion.reservarParaOferta();
        pedido.pasarA(EstadoReparto.OFRECIDO);
        Despacho despacho = despachos.save(new Despacho(pedido, camion, ahora, TIEMPO_PARA_RESPONDER));
        log.info("Pedido #{} ofrecido a {} ({}) entre {} candidatos, regla: {}", pedido.getId(),
                camion.getPlaca(), camion.getChofer(), candidatos.size(), estrategia.nombre());
        avisar(despacho);
    }

    /** Revisión periódica de la cola (la llama VigilanteOfertas): nada se queda esperando para siempre. */
    @Transactional
    public void revisarCola() {
        atenderCola();
    }

    /** Recorre los pedidos que esperan chofer, del más antiguo al más nuevo. */
    private void atenderCola() {
        for (PedidoReparto pedido : pedidos.findByEstadoInOrderByRecibidoEnAsc(EN_ESPERA)) {
            if (camiones.findByEnTurnoTrueAndEstado(EstadoCamion.LIBRE).isEmpty()) {
                return;
            }
            intentarAsignar(pedido);
        }
    }

    // ------------------------------------------------------------------ respuestas del chofer

    /**
     * Primero se guarda aquí (flush) y después se confirma por RPC. Si Pedidos no responde o
     * dice que no, la excepción deshace lo de aquí y el chofer puede intentar otra vez.
     */
    @Transactional
    public DespachoDto aceptar(Long despachoId, String placa) {
        Despacho despacho = buscarDelCamion(despachoId, placa);
        if (despacho.getEstado() == EstadoDespacho.ACEPTADO) {
            return DespachoDto.de(despacho); // doble toque del botón, o la respuesta se perdió
        }
        Camion camion = despacho.getCamion();
        despacho.aceptar(OffsetDateTime.now());
        camion.salirARuta();
        despacho.getPedido().pasarA(EstadoReparto.EN_CAMINO);
        despachos.flush(); // si el vigilante la venció justo ahora, el conflicto salta antes del RPC
        rpc.enCamino(despacho.getPedido().getId(), camion.getPlaca(), camion.getChofer());
        log.info("{} aceptó el pedido #{}", placa, despacho.getPedido().getId());
        return avisar(despacho);
    }

    @Transactional
    public DespachoDto rechazar(Long despachoId, String placa) {
        Despacho despacho = buscarDelCamion(despachoId, placa);
        despacho.rechazar(OffsetDateTime.now());
        log.info("{} rechazó el pedido #{}", placa, despacho.getPedido().getId());
        return liberarYReasignar(despacho);
    }

    /** La llama VigilanteOfertas cuando pasan los 60 s sin respuesta. */
    @Transactional
    public DespachoDto expirar(Long despachoId) {
        Despacho despacho = buscarDespacho(despachoId);
        despacho.expirar(OffsetDateTime.now());
        log.info("Oferta del pedido #{} a {} venció sin respuesta",
                despacho.getPedido().getId(), despacho.getCamion().getPlaca());
        return liberarYReasignar(despacho);
    }

    @Transactional
    public DespachoDto entregar(Long despachoId, String placa) {
        Despacho despacho = buscarDelCamion(despachoId, placa);
        if (despacho.getEstado() == EstadoDespacho.ENTREGADO) {
            return DespachoDto.de(despacho);
        }
        despacho.entregar(OffsetDateTime.now());
        despacho.getCamion().liberar();
        despacho.getPedido().pasarA(EstadoReparto.ENTREGADO);
        despachos.flush();
        rpc.entregado(despacho.getPedido().getId(), despacho.getCamion().getPlaca());
        log.info("{} entregó el pedido #{}", placa, despacho.getPedido().getId());
        DespachoDto dto = avisar(despacho);
        atenderCola(); // el camión quedó libre: ¿hay pedidos esperando?
        return dto;
    }

    private DespachoDto liberarYReasignar(Despacho despacho) {
        despacho.getCamion().liberar();
        despacho.getPedido().pasarA(EstadoReparto.POR_ASIGNAR);
        DespachoDto dto = avisar(despacho);
        intentarAsignar(despacho.getPedido()); // a otro camión (este queda excluido por 5 min)
        atenderCola();                         // y este camión libre puede atender otros pedidos
        return dto;
    }

    // ------------------------------------------------------------------ flota

    @Transactional(readOnly = true)
    public List<CamionDto> camiones() {
        return camiones.findAllByOrderByPlacaAsc().stream().map(CamionDto::de).toList();
    }

    /** El chofer entra o sale de turno. Al entrar, puede recibir pedidos que estaban esperando. */
    @Transactional
    public CamionDto cambiarTurno(String placa, boolean enTurno) {
        Camion camion = buscarCamion(placa);
        camion.cambiarTurno(enTurno);
        log.info("{} {} de turno", placa, enTurno ? "entró" : "salió");
        if (enTurno) {
            atenderCola();
        }
        return CamionDto.de(camion);
    }

    @Transactional(readOnly = true)
    public Optional<DespachoDto> activoDe(String placa) {
        return despachos.findFirstByCamionPlacaAndEstadoInOrderByIdDesc(placa, ACTIVOS).map(DespachoDto::de);
    }

    /** El camino del camión al cliente de su oferta o entrega actual. Sin GPS, sale de la bodega. */
    @Transactional(readOnly = true)
    public RutaService.Ruta rutaDe(String placa) {
        DespachoDto actual = activoDe(placa)
                .orElseThrow(() -> new DespachoInvalidoException("No tienes un pedido activo"));
        if (actual.lat() == null || actual.lon() == null) {
            throw new RutaNoDisponibleException("Este pedido no tiene ubicación en el mapa");
        }
        ClientePedidos.PosicionRemota camion = rpc.posiciones().get(placa);
        return camion == null
                ? rutas.ruta(BODEGA_LAT, BODEGA_LON, actual.lat(), actual.lon())
                : rutas.ruta(camion.lat(), camion.lon(), actual.lat(), actual.lon());
    }

    @Transactional(readOnly = true)
    public List<DespachoDto> activos() {
        return despachos.findByEstadoInOrderByIdDesc(ACTIVOS).stream().map(DespachoDto::de).toList();
    }

    @Transactional(readOnly = true)
    public List<Long> ofertasVencidas() {
        return despachos.idsVencidos(EstadoDespacho.OFRECIDO, OffsetDateTime.now());
    }

    // ------------------------------------------------------------------ apoyo

    private DespachoDto avisar(Despacho despacho) {
        DespachoDto dto = DespachoDto.de(despacho);
        publicar(DespachoMensaje.de(dto));
        return dto;
    }

    private void publicar(DespachoMensaje mensaje) {
        bandeja.guardar(mensaje.ruta(), mensaje.eventoId(), mensaje);
    }

    private long entregasHoy(Camion camion) {
        OffsetDateTime inicioDelDia = OffsetDateTime.now().truncatedTo(ChronoUnit.DAYS);
        return despachos.countByCamionIdAndEstadoAndEntregadoEnAfter(camion.getId(), EstadoDespacho.ENTREGADO, inicioDelDia);
    }

    /** Tiempo por las calles, con A* mejorado; null si no hay GPS o el punto está fuera del mapa. */
    private Double minutosRuta(ClientePedidos.PosicionRemota posicion, PedidoReparto pedido) {
        if (posicion == null || pedido.getLat() == null || pedido.getLon() == null) {
            return null;
        }
        try {
            return rutas.ruta(posicion.lat(), posicion.lon(), pedido.getLat(), pedido.getLon()).segundos() / 60;
        } catch (RutaNoDisponibleException e) {
            return null;
        }
    }

    private static Double distanciaKm(ClientePedidos.PosicionRemota posicion, PedidoReparto pedido) {
        if (posicion == null || pedido.getLat() == null || pedido.getLon() == null) {
            return null;
        }
        return Distancia.km(posicion.lat(), posicion.lon(), pedido.getLat(), pedido.getLon());
    }

    private Camion buscarCamion(String placa) {
        return camiones.findByPlaca(placa.trim().toUpperCase())
                .orElseThrow(() -> new NoEncontradoException("El camión", placa));
    }

    private Despacho buscarDespacho(Long id) {
        return despachos.findById(id).orElseThrow(() -> new NoEncontradoException("La oferta", id));
    }

    private Despacho buscarDelCamion(Long id, String placa) {
        Despacho despacho = buscarDespacho(id);
        if (!despacho.getCamion().getPlaca().equalsIgnoreCase(placa.trim())) {
            throw new DespachoInvalidoException("Esta oferta no es para el camión " + placa);
        }
        return despacho;
    }
}
