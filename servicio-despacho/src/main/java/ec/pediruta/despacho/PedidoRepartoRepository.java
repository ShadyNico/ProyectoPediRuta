package ec.pediruta.despacho;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface PedidoRepartoRepository extends JpaRepository<PedidoReparto, Long> {

    /** La cola de espera, del más antiguo al más nuevo (FIFO). */
    List<PedidoReparto> findByEstadoInOrderByRecibidoEnAsc(Collection<EstadoReparto> estados);
}
