package ec.pediruta.despacho;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface DespachoRepository extends JpaRepository<Despacho, Long> {

    Optional<Despacho> findFirstByPedidoIdAndEstadoInOrderByIdDesc(Long pedidoId, Collection<EstadoDespacho> estados);

    /** Camiones que hace poco rechazaron (o dejaron vencer) este pedido: no se les vuelve a ofrecer. */
    @Query("""
            select d.camion.id from Despacho d
            where d.pedido.id = :pedidoId and d.estado in :estados and d.respondidoEn > :desde""")
    Set<Long> camionesQueNoRespondieron(@Param("pedidoId") Long pedidoId,
                                        @Param("estados") Collection<EstadoDespacho> estados,
                                        @Param("desde") OffsetDateTime desde);

    long countByCamionIdAndEstadoAndEntregadoEnAfter(Long camionId, EstadoDespacho estado, OffsetDateTime desde);

    @Query("select d.id from Despacho d where d.estado = :estado and d.expiraEn < :ahora")
    List<Long> idsVencidos(@Param("estado") EstadoDespacho estado, @Param("ahora") OffsetDateTime ahora);

    Optional<Despacho> findFirstByCamionPlacaAndEstadoInOrderByIdDesc(String placa, Collection<EstadoDespacho> estados);

    List<Despacho> findByEstadoInOrderByIdDesc(Collection<EstadoDespacho> estados);
}
