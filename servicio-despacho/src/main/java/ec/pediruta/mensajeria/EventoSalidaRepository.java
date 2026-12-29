package ec.pediruta.mensajeria;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

public interface EventoSalidaRepository extends JpaRepository<EventoSalida, Long> {

    List<EventoSalida> findTop50ByEnviadoEnIsNullOrderByIdAsc();

    @Modifying
    @Transactional
    @Query("update EventoSalida e set e.enviadoEn = :ahora where e.id = :id")
    void marcarEnviado(@Param("id") Long id, @Param("ahora") OffsetDateTime ahora);

    @Modifying
    @Transactional
    @Query("delete from EventoSalida e where e.enviadoEn < :limite")
    int borrarEnviadosAntesDe(@Param("limite") OffsetDateTime limite);
}
