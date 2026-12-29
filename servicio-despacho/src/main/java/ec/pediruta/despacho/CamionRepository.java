package ec.pediruta.despacho;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CamionRepository extends JpaRepository<Camion, Long> {

    Optional<Camion> findByPlaca(String placa);

    List<Camion> findByEnTurnoTrueAndEstado(EstadoCamion estado);

    List<Camion> findAllByOrderByPlacaAsc();
}
