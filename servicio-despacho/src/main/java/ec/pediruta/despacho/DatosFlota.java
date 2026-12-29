package ec.pediruta.despacho;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Flota de ejemplo (la primera vez). Las placas coinciden con el simulador GPS,
 * así cada camión del mapa es el mismo que recibe pedidos.
 */
@Slf4j
@Component
public class DatosFlota implements CommandLineRunner {

    private final CamionRepository camiones;

    public DatosFlota(CamionRepository camiones) {
        this.camiones = camiones;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (camiones.count() > 0) {
            return;
        }
        List<Camion> flota = List.of(
                new Camion("PBA-1234", "Juan Pérez", "0991234567", "Norte", new BigDecimal("1500"), true),
                new Camion("PBC-5678", "Ana Toapanta", "0997654321", "Centro", new BigDecimal("1200"), true),
                new Camion("PBD-9012", "Luis Mora", "0981122334", "Sur", new BigDecimal("1500"), true),
                new Camion("PBE-3456", "Carlos Vera", "0985566778", "Norte", new BigDecimal("800"), false));
        camiones.saveAll(flota);
        log.info("Flota inicial cargada: {} camiones", flota.size());
    }
}
