package ec.pediruta.despacho;

import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Regla del Sprint 3 (la reemplazó AsignacionPorTiempoDeRuta). En orden de importancia:
 * 1. Un camión de la MISMA ZONA del cliente.
 * 2. El más CERCANO (línea recta desde su última posición GPS).
 * 3. El que MENOS ENTREGAS lleva hoy (reparte el trabajo).
 * 4. El de MENOR CAPACIDAD que alcance (deja los camiones grandes para pedidos grandes).
 */
@Component
public class AsignacionPorZonaYCercania implements EstrategiaAsignacion {

    @Override
    public String nombre() {
        return "zona, cercanía y carga de trabajo";
    }

    @Override
    public Optional<Camion> elegir(Solicitud solicitud, List<Candidato> candidatos) {
        Comparator<Candidato> orden = Comparator
                .comparingInt((Candidato c) -> Objects.equals(c.camion().getZona(), solicitud.zona()) ? 0 : 1)
                .thenComparingDouble(c -> c.distanciaKm() == null ? Double.MAX_VALUE : c.distanciaKm())
                .thenComparingLong(Candidato::entregasHoy)
                .thenComparing(c -> c.camion().getCapacidadKg());
        return candidatos.stream().min(orden).map(Candidato::camion);
    }
}
