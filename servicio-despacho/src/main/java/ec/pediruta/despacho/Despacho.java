package ec.pediruta.despacho;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Duration;
import java.time.OffsetDateTime;

/**
 * Una oferta de un pedido a un camión. Si el chofer la rechaza o la deja
 * vencer, queda en el historial y se crea otra para otro camión.
 */
@Entity
@Table(name = "despacho")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Despacho {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pedido_id")
    private PedidoReparto pedido;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "camion_id")
    private Camion camion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private EstadoDespacho estado = EstadoDespacho.OFRECIDO;

    @Column(name = "ofrecido_en", nullable = false)
    private OffsetDateTime ofrecidoEn;

    @Column(name = "expira_en", nullable = false)
    private OffsetDateTime expiraEn;

    @Column(name = "respondido_en")
    private OffsetDateTime respondidoEn;

    @Column(name = "entregado_en")
    private OffsetDateTime entregadoEn;

    /** Evita que "aceptar" y "vencer" ocurran a la vez sobre la misma oferta. */
    @Version
    private Long version;

    public Despacho(PedidoReparto pedido, Camion camion, OffsetDateTime ahora, Duration plazo) {
        this.pedido = pedido;
        this.camion = camion;
        this.ofrecidoEn = ahora;
        this.expiraEn = ahora.plus(plazo);
    }

    void aceptar(OffsetDateTime ahora) {
        exigir(EstadoDespacho.OFRECIDO, "Esta oferta ya no está disponible");
        if (ahora.isAfter(expiraEn)) {
            throw new DespachoInvalidoException("La oferta venció: el pedido pasó a otro chofer");
        }
        estado = EstadoDespacho.ACEPTADO;
        respondidoEn = ahora;
    }

    /**
     * Pedidos ya confirmó la salida, pero aquí no quedó registrada (se perdió la respuesta).
     * No se revisa el plazo: la aceptación ya ocurrió.
     */
    void confirmarSalida(OffsetDateTime ahora) {
        exigir(EstadoDespacho.OFRECIDO, "Esta oferta ya fue respondida");
        estado = EstadoDespacho.ACEPTADO;
        respondidoEn = ahora;
    }

    void rechazar(OffsetDateTime ahora) {
        exigir(EstadoDespacho.OFRECIDO, "Esta oferta ya no está disponible");
        estado = EstadoDespacho.RECHAZADO;
        respondidoEn = ahora;
    }

    void expirar(OffsetDateTime ahora) {
        exigir(EstadoDespacho.OFRECIDO, "Esta oferta ya fue respondida");
        estado = EstadoDespacho.EXPIRADO;
        respondidoEn = ahora;
    }

    void entregar(OffsetDateTime ahora) {
        exigir(EstadoDespacho.ACEPTADO, "Solo se puede entregar un pedido aceptado");
        estado = EstadoDespacho.ENTREGADO;
        entregadoEn = ahora;
    }

    boolean vencida(OffsetDateTime ahora) {
        return estado == EstadoDespacho.OFRECIDO && ahora.isAfter(expiraEn);
    }

    private void exigir(EstadoDespacho esperado, String mensaje) {
        if (estado != esperado) {
            throw new DespachoInvalidoException(mensaje);
        }
    }
}
