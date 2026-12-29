package ec.pediruta.pedidos;

import ec.pediruta.inventario.Producto;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Entity
@Table(name = "pedido")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Pedido {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String cliente;

    @Column(nullable = false, length = 250)
    private String direccion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoPedido estado = EstadoPedido.PENDIENTE;

    @Column(name = "creado_en", nullable = false)
    private OffsetDateTime creadoEn = OffsetDateTime.now();

    @Column(name = "actualizado_en", nullable = false)
    private OffsetDateTime actualizadoEn = OffsetDateTime.now();

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal total = BigDecimal.ZERO;

    @Column(name = "peso_kg", nullable = false, precision = 10, scale = 2)
    private BigDecimal pesoKg = BigDecimal.ZERO;

    @OneToMany(mappedBy = "pedido", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<PedidoItem> items = new ArrayList<>();

    // ---- Ubicación de entrega (Sprint 3). Nulas en los pedidos del Sprint 1. ----
    private Double lat;
    private Double lon;

    @Column(length = 40)
    private String zona;

    // ---- Asignación de chofer (copia para mostrar rápido; el detalle está en Despacho) ----
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private AsignacionEstado asignacion;

    @Column(name = "placa_asignada", length = 10)
    private String placaAsignada;

    @Column(name = "chofer_asignado", length = 120)
    private String choferAsignado;

    /** Usuario que hizo el pedido (Sprint 4). Nulo en los pedidos anteriores al login. */
    @Column(name = "creado_por", length = 40)
    private String creadoPor;

    /** Evita que dos bodegueros cambien el mismo pedido al mismo tiempo. */
    @Version
    private Long version;

    public Pedido(String cliente, String direccion) {
        this.cliente = cliente.trim();
        this.direccion = direccion.trim();
    }

    public void agregarItem(Producto producto, int cantidad) {
        PedidoItem item = new PedidoItem(this, producto.getId(), producto.getNombre(),
                cantidad, producto.getPrecio());
        items.add(item);
        total = total.add(item.subtotal());
        pesoKg = pesoKg.add(producto.getPesoKg().multiply(BigDecimal.valueOf(cantidad)));
    }

    public void registrarAutor(String usuario) {
        this.creadoPor = usuario;
    }

    public boolean esDe(String usuario) {
        return usuario != null && usuario.equalsIgnoreCase(creadoPor);
    }

    public void ubicar(double lat, double lon, String zona) {
        this.lat = lat;
        this.lon = lon;
        this.zona = zona;
    }

    /** Devuelve true si algo cambió (para no avisar de más por WebSocket). */
    public boolean actualizarAsignacion(AsignacionEstado estadoAsignacion, String placa, String chofer) {
        boolean cambio = estadoAsignacion != asignacion
                || !java.util.Objects.equals(placa, placaAsignada)
                || !java.util.Objects.equals(chofer, choferAsignado);
        asignacion = estadoAsignacion;
        placaAsignada = placa;
        choferAsignado = chofer;
        if (cambio) {
            actualizadoEn = OffsetDateTime.now();
        }
        return cambio;
    }

    public void cambiarEstado(EstadoPedido nuevo) {
        if (!estado.puedePasarA(nuevo)) {
            throw new TransicionInvalidaException(id, estado, nuevo);
        }
        estado = nuevo;
        actualizadoEn = OffsetDateTime.now();
    }

    public List<PedidoItem> getItems() {
        return Collections.unmodifiableList(items);
    }
}
