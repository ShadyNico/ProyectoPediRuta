package ec.pediruta.notificaciones;

/** Un aviso ya redactado, todavía sin guardar. */
public record Aviso(String destino, String titulo, String texto, Long pedidoId) {

    static final String BODEGA = "rol:BODEGA";

    static String usuario(String usuario) {
        return "usuario:" + usuario.toLowerCase();
    }

    static String placa(String placa) {
        return "placa:" + placa.toUpperCase();
    }
}
