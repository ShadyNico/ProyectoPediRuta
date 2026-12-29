package ec.pediruta.notificaciones;

import ec.pediruta.seguridad.Rol;
import ec.pediruta.seguridad.UsuarioSesion;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificacionServiceTest {

    private final NotificacionRepository repo = mock(NotificacionRepository.class);
    private final NotificacionService servicio = new NotificacionService(repo);
    private final List<Aviso> avisos = List.of(new Aviso("rol:BODEGA", "Pedido #1 nuevo", "texto", 1L));

    @Test
    void unEventoNuevoSeGuarda() {
        servicio.guardar("e1", avisos);
        verify(repo, times(1)).save(any());
    }

    @Test
    void elMismoEventoDosVecesNoDuplicaElAviso() {
        when(repo.existsByEventoIdAndDestino("e1", "rol:BODEGA")).thenReturn(true);
        servicio.guardar("e1", avisos);
        verify(repo, never()).save(any());
    }

    @Test
    void cadaQuienVeSoloLoSuyo() {
        assertThat(NotificacionService.destinosDe(sesion("tienda", Rol.CLIENTE, null)))
                .containsExactly("usuario:tienda");
        assertThat(NotificacionService.destinosDe(sesion("ana", Rol.CHOFER, "PBC-5678")))
                .containsExactly("usuario:ana", "placa:PBC-5678");
        assertThat(NotificacionService.destinosDe(sesion("bodega", Rol.BODEGA, null)))
                .containsExactly("usuario:bodega", "rol:BODEGA");
    }

    private static UsuarioSesion sesion(String usuario, Rol rol, String placa) {
        return new UsuarioSesion(usuario, usuario, rol, placa, Instant.now().plusSeconds(60));
    }
}
