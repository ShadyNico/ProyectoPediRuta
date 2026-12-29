package ec.pediruta.despacho;

import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Regla del Sprint 6 (patrón Strategy: reemplaza a la anterior sin cambiar quién la usa).
 * En orden de importancia:
 * 1. Un camión de la MISMA ZONA del cliente.
 * 2. El que LLEGA ANTES por las calles reales (A* mejorado), no el más cercano en línea recta:
 *    un camión a 500 m puede tardar más si hay un río o una calle de un solo sentido de por medio.
 * 3. El que MENOS ENTREGAS lleva hoy.
 * 4. El de MENOR CAPACIDAD que alcance.
 */
@Primary
@Component
public class AsignacionPorTiempoDeRuta implements EstrategiaAsignacion {

    @Override
    public String nombre() {
        return "zona, tiempo de llegada por las calles y carga de trabajo";
    }

    @Override
    public Optional<Camion> elegir(Solicitud solicitud, List<Candidato> candidatos) {
        Comparator<Candidato> orden = Comparator
                .comparingInt((Candidato c) -> Objects.equals(c.camion().getZona(), solicitud.zona()) ? 0 : 1)
                .thenComparingDouble(c -> c.minutosRuta() == null ? Double.MAX_VALUE : c.minutosRuta())
                .thenComparingLong(Candidato::entregasHoy)
                .thenComparing(c -> c.camion().getCapacidadKg());
        return candidatos.stream().min(orden).map(Candidato::camion);
    }
}
