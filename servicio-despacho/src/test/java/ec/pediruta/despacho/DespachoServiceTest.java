package ec.pediruta.despacho;

import ec.pediruta.mensajeria.BandejaSalida;
import ec.pediruta.remoto.PedidoRemoto;
import ec.pediruta.remoto.PedidosRpc;
import ec.pediruta.remoto.ServicioNoDisponibleException;
import ec.pediruta.rutas.RutaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** El ciclo de la oferta cuando el otro servicio está al otro lado de la red. */
class DespachoServiceTest {

    private final CamionRepository camiones = mock(CamionRepository.class);
    private final DespachoRepository despachos = mock(DespachoRepository.class);
    private final PedidoRepartoRepository pedidos = mock(PedidoRepartoRepository.class);
    private final PedidosRpc rpc = mock(PedidosRpc.class);
    private final BandejaSalida bandeja = mock(BandejaSalida.class);
    private final DespachoService servicio = new DespachoService(camiones, despachos, pedidos,
            new AsignacionPorTiempoDeRuta(), rpc, bandeja, mock(RutaService.class));

    private final Camion ana = new Camion("PBC-5678", "Ana", null, "Centro", new BigDecimal("1200"), true);

    @BeforeEach
    void preparar() {
        when(pedidos.save(any())).thenAnswer(i -> i.getArgument(0));
        when(despachos.save(any())).thenAnswer(i -> i.getArgument(0));
        when(despachos.camionesQueNoRespondieron(any(), any(), any())).thenReturn(new HashSet<>());
        when(camiones.findByPlaca("PBC-5678")).thenReturn(Optional.of(ana));
    }

    private static PedidoRemoto remoto(String estado, String placa) {
        return new PedidoRemoto(7L, "Tienda", "Av. Quito", estado, BigDecimal.TEN, BigDecimal.ONE, List.of(),
                -0.25, -79.17, "Centro", placa, placa == null ? null : "Ana", "tienda");
    }

    private Despacho ofertaParaAna() {
        PedidoReparto pedido = new PedidoReparto(remoto("LISTO", null));
        pedido.pasarA(EstadoReparto.OFRECIDO);
        ana.reservarParaOferta();
        Despacho d = new Despacho(pedido, ana, OffsetDateTime.now(), Duration.ofSeconds(60));
        when(despachos.findById(5L)).thenReturn(Optional.of(d));
        return d;
    }

    @Test
    void unPedidoListoSeOfreceYSeAvisaPorLaCola() {
        when(camiones.findByEnTurnoTrueAndEstado(EstadoCamion.LIBRE)).thenReturn(List.of(ana));

        servicio.recibir(remoto("LISTO", null));

        assertThat(ana.getEstado()).isEqualTo(EstadoCamion.OFERTA);
        verify(bandeja).guardar(eq("despacho.ofrecido"), anyString(), any());
    }

    @Test
    void elMismoPedidoDosVecesNoCreaDosOfertas() {
        PedidoReparto conocido = new PedidoReparto(remoto("LISTO", null));
        conocido.pasarA(EstadoReparto.OFRECIDO);
        when(pedidos.findById(7L)).thenReturn(Optional.of(conocido));

        servicio.recibir(remoto("LISTO", null));

        verify(despachos, never()).save(any());
    }

    @Test
    void sinCamionesAvisaUnaSolaVez() {
        when(camiones.findByEnTurnoTrueAndEstado(EstadoCamion.LIBRE)).thenReturn(List.of());
        servicio.recibir(remoto("LISTO", null));
        verify(bandeja, times(1)).guardar(eq("despacho.sin_chofer"), anyString(), any());
    }

    @Test
    void aceptarLoConfirmaPorRpc() {
        Despacho d = ofertaParaAna();
        servicio.aceptar(5L, "PBC-5678");

        verify(rpc).enCamino(7L, "PBC-5678", "Ana");
        assertThat(d.getEstado()).isEqualTo(EstadoDespacho.ACEPTADO);
        assertThat(ana.getEstado()).isEqualTo(EstadoCamion.EN_RUTA);
    }

    @Test
    void siPedidosNoRespondeNoSeAnunciaLaSalida() {
        ofertaParaAna();
        doThrow(new ServicioNoDisponibleException()).when(rpc).enCamino(anyLong(), anyString(), anyString());

        // La excepción hace que la transacción deshaga lo guardado
        assertThatThrownBy(() -> servicio.aceptar(5L, "PBC-5678")).isInstanceOf(ServicioNoDisponibleException.class);
        verify(bandeja, never()).guardar(anyString(), anyString(), any());
    }

    @Test
    void aceptarDosVecesNoRepiteElRpc() {
        ofertaParaAna();
        servicio.aceptar(5L, "PBC-5678");
        servicio.aceptar(5L, "PBC-5678");
        verify(rpc, times(1)).enCamino(anyLong(), anyString(), anyString());
    }

    @Test
    void siSePerdioLaRespuestaLaConciliacionLoCorrige() {
        Despacho d = ofertaParaAna();
        when(pedidos.findById(7L)).thenReturn(Optional.of(d.getPedido()));
        when(despachos.findFirstByPedidoIdAndEstadoInOrderByIdDesc(eq(7L), any())).thenReturn(Optional.of(d));

        servicio.recibir(remoto("EN_CAMINO", "PBC-5678")); // Pedidos sí lo registró

        assertThat(d.getEstado()).isEqualTo(EstadoDespacho.ACEPTADO);
        assertThat(d.getPedido().getEstado()).isEqualTo(EstadoReparto.EN_CAMINO);
    }

    @Test
    void unPedidoEnCaminoDeAntesDeSepararLosServiciosSeAdopta() {
        servicio.recibir(remoto("EN_CAMINO", "PBC-5678"));

        assertThat(ana.getEstado()).isEqualTo(EstadoCamion.EN_RUTA);
        verify(despachos).save(any());
        verify(rpc, never()).enCamino(anyLong(), anyString(), anyString());
    }
}
