package ec.pediruta.mensajeria;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/** Un evento guardado en la base, esperando ser enviado a RabbitMQ (ver BandejaSalida). */
@Entity
@Table(name = "evento_salida")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EventoSalida {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "evento_id", nullable = false, unique = true, length = 40)
    private String eventoId;

    /** Clave de enrutamiento, por ejemplo "pedido.listo". */
    @Column(nullable = false, length = 60)
    private String ruta;

    @Column(nullable = false, columnDefinition = "text")
    private String contenido;

    @Column(name = "creado_en", nullable = false)
    private OffsetDateTime creadoEn = OffsetDateTime.now();

    @Column(name = "enviado_en")
    private OffsetDateTime enviadoEn;

    public EventoSalida(String eventoId, String ruta, String contenido) {
        this.eventoId = eventoId;
        this.ruta = ruta;
        this.contenido = contenido;
    }
}
