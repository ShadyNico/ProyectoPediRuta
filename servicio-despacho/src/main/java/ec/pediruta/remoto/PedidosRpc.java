package ec.pediruta.remoto;

import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Envuelve las llamadas RPC y decide qué hacer cuando el otro servicio no contesta:
 * - Aceptar y entregar: se rechaza con 503 (consistencia, CP). No puede salir un camión
 *   con un pedido que Pedidos no confirmó.
 * - Posiciones GPS: se sigue sin ellas (disponibilidad, AP). Se asigna solo por zona.
 */
@Slf4j
@Component
public class PedidosRpc {

    private static final long VIGENCIA_POSICIONES_MS = 2000;

    private final ClientePedidos cliente;
    private volatile Map<String, ClientePedidos.PosicionRemota> posiciones = Map.of();
    private volatile long consultadasEnMs;

    public PedidosRpc(ClientePedidos cliente) {
        this.cliente = cliente;
    }

    public List<PedidoRemoto> paraDespacho() {
        return llamar(cliente::paraDespacho);
    }

    public void enCamino(Long pedidoId, String placa, String chofer) {
        llamar(() -> cliente.enCamino(pedidoId, new ClientePedidos.Salida(placa, chofer)));
    }

    public void entregado(Long pedidoId, String placa) {
        llamar(() -> cliente.entregado(pedidoId, new ClientePedidos.Entrega(placa)));
    }

    /** Última posición por placa; mapa vacío si no se pueden consultar. Se reutiliza 2 s. */
    public Map<String, ClientePedidos.PosicionRemota> posiciones() {
        long ahora = System.currentTimeMillis();
        if (ahora - consultadasEnMs > VIGENCIA_POSICIONES_MS) {
            consultadasEnMs = ahora;
            try {
                posiciones = llamar(cliente::posiciones).stream()
                        .collect(Collectors.toMap(ClientePedidos.PosicionRemota::placa, Function.identity(), (a, b) -> b));
            } catch (ServicioNoDisponibleException e) {
                posiciones = Map.of();
                log.info("Sin posiciones GPS: se asigna solo por zona y carga de trabajo");
            }
        }
        return posiciones;
    }

    private static <T> T llamar(Supplier<T> llamada) {
        try {
            return llamada.get();
        } catch (FeignException e) { // incluye tiempo agotado y conexión rechazada
            log.warn("RPC a Pedidos falló: {}", e.getMessage());
            throw new ServicioNoDisponibleException();
        }
    }
}
