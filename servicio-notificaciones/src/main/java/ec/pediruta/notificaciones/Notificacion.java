package ec.pediruta.notificaciones;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Un aviso para alguien. La pareja (evento, destino) es única: si RabbitMQ entrega el mismo
 * mensaje dos veces, la persona ve el aviso una sola vez.
 */
@Entity
@Table(name = "notificacion",
        uniqueConstraints = @UniqueConstraint(name = "uk_evento_destino", columnNames = {"evento_id", "destino"}),
        indexes = @Index(name = "ix_notificacion_destino", columnList = "destino"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notificacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "evento_id", nullable = false, length = 40)
    private String eventoId;

    /** "usuario:tienda", "rol:BODEGA" o "placa:PBC-5678". */
    @Column(nullable = false, length = 60)
    private String destino;

    @Column(nullable = false, length = 120)
    private String titulo;

    @Column(nullable = false, length = 300)
    private String texto;

    @Column(name = "pedido_id")
    private Long pedidoId;

    @Column(nullable = false)
    private boolean leida;

    @Column(name = "creada_en", nullable = false)
    private OffsetDateTime creadaEn = OffsetDateTime.now();

    public Notificacion(String eventoId, Aviso aviso) {
        this.eventoId = eventoId;
        this.destino = aviso.destino();
        this.titulo = aviso.titulo();
        this.texto = aviso.texto();
        this.pedidoId = aviso.pedidoId();
    }
}
