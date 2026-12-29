package ec.pediruta.notificaciones;

import ec.pediruta.seguridad.Rol;
import ec.pediruta.seguridad.UsuarioSesion;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
public class NotificacionService {

    private final NotificacionRepository notificaciones;

    public NotificacionService(NotificacionRepository notificaciones) {
        this.notificaciones = notificaciones;
    }

    /** Guarda los avisos de un evento. Si el evento ya se procesó, no hace nada (idempotente). */
    @Transactional
    public void guardar(String eventoId, List<Aviso> avisos) {
        for (Aviso aviso : avisos) {
            if (notificaciones.existsByEventoIdAndDestino(eventoId, aviso.destino())) {
                log.info("Evento {} repetido: se ignora", eventoId);
                continue;
            }
            notificaciones.save(new Notificacion(eventoId, aviso));
            log.info("Aviso para {}: {}", aviso.destino(), aviso.titulo());
        }
    }

    @Transactional(readOnly = true)
    public Bandeja bandejaDe(UsuarioSesion usuario) {
        List<String> destinos = destinosDe(usuario);
        List<Item> lista = notificaciones.findTop30ByDestinoInOrderByIdDesc(destinos).stream().map(Item::de).toList();
        return new Bandeja(notificaciones.countByDestinoInAndLeidaFalse(destinos), lista);
    }

    @Transactional
    public void marcarLeidas(UsuarioSesion usuario) {
        notificaciones.marcarLeidas(destinosDe(usuario));
    }

    /** Lo que cada persona puede ver: lo suyo, lo de su camión y, en la bodega, lo de la bodega. */
    static List<String> destinosDe(UsuarioSesion usuario) {
        List<String> destinos = new ArrayList<>();
        destinos.add(Aviso.usuario(usuario.usuario()));
        if (usuario.rol() == Rol.BODEGA || usuario.rol() == Rol.ADMIN) {
            destinos.add(Aviso.BODEGA);
        }
        if (usuario.rol() == Rol.CHOFER && usuario.placa() != null) {
            destinos.add(Aviso.placa(usuario.placa()));
        }
        return destinos;
    }

    public record Item(Long id, String titulo, String texto, Long pedidoId, boolean leida, OffsetDateTime creadaEn) {

        static Item de(Notificacion n) {
            return new Item(n.getId(), n.getTitulo(), n.getTexto(), n.getPedidoId(), n.isLeida(), n.getCreadaEn());
        }
    }

    public record Bandeja(long sinLeer, List<Item> avisos) {
    }
}
