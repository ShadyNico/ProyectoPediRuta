package ec.pediruta.notificaciones;

import ec.pediruta.mensajeria.DespachoMensaje;
import ec.pediruta.mensajeria.PedidoMensaje;

import java.util.List;

/** Decide a quién avisar y con qué palabras. No toca la base ni la cola: es fácil de probar. */
public final class Redactor {

    private Redactor() {
    }

    public static List<Aviso> redactar(PedidoMensaje mensaje) {
        PedidoMensaje.Pedido p = mensaje.pedido();
        String numero = "Pedido #" + p.id();
        return switch (p.estado()) {
            case "PENDIENTE" -> List.of(new Aviso(Aviso.BODEGA, numero + " nuevo",
                    p.cliente() + " hizo un pedido para la zona " + p.zona(), p.id()));
            case "PREPARANDO" -> alCliente(p, numero + " en preparación", "La bodega ya está armando tu pedido");
            case "LISTO" -> alCliente(p, numero + " listo", "Estamos buscando un chofer para llevártelo");
            case "EN_CAMINO" -> alCliente(p, numero + " en camino",
                    "Lo lleva " + p.choferAsignado() + " (" + p.placaAsignada() + ")");
            case "ENTREGADO" -> alCliente(p, numero + " entregado", "Gracias por tu compra");
            case "CANCELADO" -> alCliente(p, numero + " cancelado", "La bodega canceló este pedido");
            default -> List.of();
        };
    }

    public static List<Aviso> redactar(DespachoMensaje mensaje) {
        DespachoMensaje.Despacho d = mensaje.despacho();
        String numero = "Pedido #" + mensaje.pedidoId();
        return switch (mensaje.tipo()) {
            case "OFRECIDO" -> List.of(new Aviso(Aviso.placa(d.placa()), numero + " para ti",
                    d.cliente() + ", zona " + d.zona() + ". Tienes 60 segundos para aceptar", mensaje.pedidoId()));
            case "SIN_CHOFER" -> List.of(new Aviso(Aviso.BODEGA, numero + " sin chofer",
                    "No hay camión libre: queda en espera", mensaje.pedidoId()));
            case "ENTREGADO" -> List.of(new Aviso(Aviso.BODEGA, numero + " entregado",
                    d.chofer() + " (" + d.placa() + ") completó la entrega", mensaje.pedidoId()));
            default -> List.of();
        };
    }

    /** Los pedidos anteriores al login no tienen dueño: no hay a quién avisar. */
    private static List<Aviso> alCliente(PedidoMensaje.Pedido p, String titulo, String texto) {
        return p.creadoPor() == null ? List.of()
                : List.of(new Aviso(Aviso.usuario(p.creadoPor()), titulo, texto, p.id()));
    }
}
