package ec.pediruta.remoto;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

/**
 * RPC con OpenFeign: se llama como un método de Java, pero por debajo viaja una petición
 * HTTP al servicio de Pedidos. Por eso puede fallar o tardar (ver PedidosRpc).
 */
@FeignClient(name = "pedidos", url = "${pediruta.servicios.pedidos}", configuration = ConfiguracionRpc.class)
public interface ClientePedidos {

    @GetMapping("/interno/pedidos/para-despacho")
    List<PedidoRemoto> paraDespacho();

    @PostMapping("/interno/pedidos/{id}/en-camino")
    PedidoRemoto enCamino(@PathVariable("id") Long id, @RequestBody Salida salida);

    @PostMapping("/interno/pedidos/{id}/entregado")
    PedidoRemoto entregado(@PathVariable("id") Long id, @RequestBody Entrega entrega);

    @GetMapping("/interno/posiciones")
    List<PosicionRemota> posiciones();

    record Salida(String placa, String chofer) {
    }

    record Entrega(String placa) {
    }

    record PosicionRemota(String placa, double lat, double lon) {
    }
}
