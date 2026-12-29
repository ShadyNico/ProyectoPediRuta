package ec.pediruta.despacho;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Camión de la distribuidora con su chofer fijo.
 *
 * Tiene @Version igual que Producto: si dos pedidos quedan listos al mismo
 * tiempo, solo uno puede reservar este camión (el otro reintenta con otro).
 */
@Entity
@Table(name = "camion")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Camion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 10)
    private String placa;

    @Column(nullable = false, length = 120)
    private String chofer;

    @Column(length = 20)
    private String telefono;

    /** Zona habitual del camión (Norte, Centro o Sur). */
    @Column(nullable = false, length = 40)
    private String zona;

    @Column(name = "capacidad_kg", nullable = false, precision = 8, scale = 2)
    private BigDecimal capacidadKg;

    @Column(name = "en_turno", nullable = false)
    private boolean enTurno;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private EstadoCamion estado = EstadoCamion.LIBRE;

    @Version
    private Long version;

    public Camion(String placa, String chofer, String telefono, String zona, BigDecimal capacidadKg, boolean enTurno) {
        this.placa = placa;
        this.chofer = chofer;
        this.telefono = telefono;
        this.zona = zona;
        this.capacidadKg = capacidadKg;
        this.enTurno = enTurno;
    }

    public boolean disponible() {
        return enTurno && estado == EstadoCamion.LIBRE;
    }

    public boolean alcanzaPara(BigDecimal pesoKg) {
        return capacidadKg.compareTo(pesoKg) >= 0;
    }

    void reservarParaOferta() {
        if (!disponible()) {
            throw new DespachoInvalidoException("El camión " + placa + " no está disponible");
        }
        estado = EstadoCamion.OFERTA;
    }

    void salirARuta() {
        estado = EstadoCamion.EN_RUTA;
    }

    void liberar() {
        estado = EstadoCamion.LIBRE;
    }

    void cambiarTurno(boolean entra) {
        if (!entra && estado != EstadoCamion.LIBRE) {
            throw new DespachoInvalidoException("Termina o responde el pedido actual antes de salir de turno");
        }
        enTurno = entra;
    }
}
