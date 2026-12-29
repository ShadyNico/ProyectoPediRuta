package ec.pediruta.notificaciones;

import ec.pediruta.seguridad.Sesion;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notificaciones")
public class NotificacionController {

    private final NotificacionService servicio;

    public NotificacionController(NotificacionService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public NotificacionService.Bandeja mias() {
        return servicio.bandejaDe(Sesion.actual());
    }

    @PostMapping("/leidas")
    public ResponseEntity<Void> marcarLeidas() {
        servicio.marcarLeidas(Sesion.actual());
        return ResponseEntity.noContent().build();
    }
}
