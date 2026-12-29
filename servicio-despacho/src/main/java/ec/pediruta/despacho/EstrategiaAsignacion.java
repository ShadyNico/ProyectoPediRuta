package ec.pediruta.despacho;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Patrón Strategy: CÓMO se elige el camión para un pedido.
 *
 * DespachoService no sabe qué regla se usa; solo pide "elige uno de estos".
 * Así se puede cambiar la regla sin tocar el despacho (principio abierto/cerrado
 * de SOLID). En el Sprint 6 se agrega otra estrategia que usa la distancia real
 * por las calles (A*) en lugar de la distancia en línea recta.
 */
public interface EstrategiaAsignacion {

    String nombre();

    /** Elige un camión entre los candidatos (todos libres, en turno y con capacidad suficiente). */
    Optional<Camion> elegir(Solicitud solicitud, List<Candidato> candidatos);

    /** Lo que se sabe del pedido. */
    record Solicitud(String zona, BigDecimal pesoKg) {
    }

    /**
     * @param entregasHoy  pedidos que ya entregó hoy (para repartir el trabajo)
     * @param distanciaKm  distancia en línea recta al cliente, si se conoce la posición GPS
     * @param minutosRuta  tiempo de viaje por las calles reales, si se pudo calcular (Sprint 6)
     */
    record Candidato(Camion camion, long entregasHoy, Double distanciaKm, Double minutosRuta) {
    }
}
