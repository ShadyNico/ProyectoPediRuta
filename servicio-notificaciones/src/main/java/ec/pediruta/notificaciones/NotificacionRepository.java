package ec.pediruta.notificaciones;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface NotificacionRepository extends JpaRepository<Notificacion, Long> {

    boolean existsByEventoIdAndDestino(String eventoId, String destino);

    List<Notificacion> findTop30ByDestinoInOrderByIdDesc(Collection<String> destinos);

    long countByDestinoInAndLeidaFalse(Collection<String> destinos);

    @Modifying
    @Query("update Notificacion n set n.leida = true where n.destino in :destinos and n.leida = false")
    int marcarLeidas(@Param("destinos") Collection<String> destinos);
}
