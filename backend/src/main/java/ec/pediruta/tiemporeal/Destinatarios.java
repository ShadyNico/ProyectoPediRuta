package ec.pediruta.tiemporeal;

import ec.pediruta.mensajeria.DespachoDto;
import ec.pediruta.pedidos.PedidoDto;
import ec.pediruta.seguridad.Rol;
import ec.pediruta.seguridad.UsuarioSesion;

/**
 * Decide qué mensaje en tiempo real recibe cada usuario conectado (Sprint 4).
 * Antes todos recibían todo: cualquier tienda veía los pedidos (y direcciones) de las demás.
 *
 * - ADMIN y BODEGA: todo (pedidos, posiciones de la flota, despachos).
 * - CLIENTE: sus propios pedidos. De los pedidos ajenos solo recibe un aviso "stock"
 *   sin datos, para recargar el catálogo (el stock cambió) sin ver nada privado.
 * - CHOFER: solo las ofertas y entregas de SU camión.
 */
final class Destinatarios {

    static final String AVISO_STOCK = "stock";

    private Destinatarios() {
    }

    /** Devuelve el tipo de mensaje que debe recibir este usuario, o null si no recibe nada. */
    static String tipoPara(UsuarioSesion usuario, String tipo, Object datos) {
        if (usuario == null) {
            return null;
        }
        Rol rol = usuario.rol();
        if (rol == Rol.ADMIN || rol == Rol.BODEGA) {
            return tipo;
        }
        return switch (tipo) {
            case "pedido" -> {
                if (rol != Rol.CLIENTE) {
                    yield null;
                }
                boolean esSuyo = datos instanceof PedidoDto p && usuario.usuario().equalsIgnoreCase(p.creadoPor());
                yield esSuyo ? "pedido" : AVISO_STOCK;
            }
            case "despacho" -> rol == Rol.CHOFER && datos instanceof DespachoDto d && usuario.puedeOperar(d.placa())
                    ? "despacho" : null;
            default -> null; // posiciones de la flota: solo administración y bodega
        };
    }
}
