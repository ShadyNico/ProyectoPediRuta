package ec.pediruta.despacho;

import ec.pediruta.remoto.PedidoRemoto;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Copia local de lo que Despacho necesita del pedido. El dueño sigue siendo el servicio de
 * Pedidos; tener la copia permite ofrecerlo a los choferes aunque ese servicio no responda.
 */
@Entity
@Table(name = "pedido_reparto")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PedidoReparto {

    /** El mismo número que en el servicio de Pedidos. */
    @Id
    private Long id;

    @Column(nullable = false, length = 120)
    private String cliente;

    @Column(nullable = false, length = 250)
    private String direccion;

    @Column(length = 40)
    private String zona;

    private Double lat;
    private Double lon;

    @Column(name = "peso_kg", nullable = false, precision = 10, scale = 2)
    private BigDecimal pesoKg;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal total;

    @Convert(converter = ItemsJson.class)
    @Column(columnDefinition = "text")
    private List<PedidoRemoto.Item> items;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private EstadoReparto estado = EstadoReparto.POR_ASIGNAR;

    @Column(name = "recibido_en", nullable = false)
    private OffsetDateTime recibidoEn = OffsetDateTime.now();

    @Version
    private Long version;

    public PedidoReparto(PedidoRemoto p) {
        this.id = p.id();
        this.cliente = p.cliente();
        this.direccion = p.direccion();
        this.zona = p.zona();
        this.lat = p.lat();
        this.lon = p.lon();
        this.pesoKg = p.pesoKg() == null ? BigDecimal.ZERO : p.pesoKg();
        this.total = p.total() == null ? BigDecimal.ZERO : p.total();
        this.items = p.items() == null ? List.of() : p.items();
    }

    /** Devuelve true si cambió (para no avisar lo mismo cada 5 segundos). */
    boolean pasarA(EstadoReparto nuevo) {
        boolean cambio = estado != nuevo;
        estado = nuevo;
        return cambio;
    }

    boolean esperaChofer() {
        return estado == EstadoReparto.POR_ASIGNAR || estado == EstadoReparto.SIN_CHOFER;
    }

    boolean yaSalio() {
        return estado == EstadoReparto.EN_CAMINO || estado == EstadoReparto.ENTREGADO;
    }
}
