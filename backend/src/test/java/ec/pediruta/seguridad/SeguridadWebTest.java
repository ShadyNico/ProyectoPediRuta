package ec.pediruta.seguridad;

import ec.pediruta.comun.MetricasController;
import ec.pediruta.comun.ReintentoOptimista;
import ec.pediruta.interno.InternoController;
import ec.pediruta.inventario.InventarioService;
import ec.pediruta.inventario.ProductoController;
import ec.pediruta.pedidos.EstadoPedido;
import ec.pediruta.pedidos.PedidoController;
import ec.pediruta.pedidos.PedidoDto;
import ec.pediruta.pedidos.PedidoService;
import ec.pediruta.salud.SaludController;
import ec.pediruta.tracking.TrackingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.function.Supplier;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Prueba las reglas de acceso de ConfiguracionSeguridad con tokens REALES (firmados con
 * la misma clave que usa el backend). Los servicios se simulan: no hace falta Docker.
 */
@WebMvcTest(controllers = {SaludController.class, ProductoController.class, PedidoController.class,
        InternoController.class, MetricasController.class, AuthController.class})
@Import(ConfiguracionSeguridad.class)
class SeguridadWebTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JwtEncoder emisor;

    @MockitoBean
    private JdbcTemplate jdbc;
    @MockitoBean
    private InventarioService inventario;
    @MockitoBean
    private PedidoService pedidos;
    @MockitoBean
    private TrackingService tracking;
    @MockitoBean
    private ReintentoOptimista reintento;
    @MockitoBean
    private AuthService auth;

    private String admin;
    private String bodega;
    private String tienda;
    private String ana; // chofer del camión PBC-5678
    private String servicio; // otro servicio, no una persona

    @BeforeEach
    void preparar() {
        ServicioJwt jwt = new ServicioJwt(emisor, Duration.ofHours(8), Clock.systemUTC());
        admin = jwt.emitir(new Usuario("admin", "x", "Administración", Rol.ADMIN, null)).token();
        bodega = jwt.emitir(new Usuario("bodega", "x", "Bodega Central", Rol.BODEGA, null)).token();
        tienda = jwt.emitir(new Usuario("tienda", "x", "Tienda La Esquina", Rol.CLIENTE, null)).token();
        ana = jwt.emitir(new Usuario("ana", "x", "Ana Toapanta", Rol.CHOFER, "PBC-5678")).token();

        servicio = jwt.emitir(new Usuario("servicio-despacho", "x", "Despacho", Rol.SERVICIO, null)).token();

        when(reintento.ejecutar(any())).thenAnswer(i -> ((Supplier<?>) i.getArgument(0)).get());
        PedidoDto pedido = new PedidoDto(7L, "Tienda La Esquina", "Av. Quito", EstadoPedido.PENDIENTE,
                OffsetDateTime.now(), OffsetDateTime.now(), BigDecimal.TEN, BigDecimal.ONE, List.of(),
                -0.2532, -79.1718, "Centro", null, null, null, "tienda");
        when(pedidos.crear(any(), anyString())).thenReturn(pedido);
        when(pedidos.cambiarEstado(anyLong(), any())).thenReturn(pedido);
    }

    private static MockHttpServletRequestBuilder con(MockHttpServletRequestBuilder peticion, String token) {
        return peticion.header("Authorization", "Bearer " + token);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder peticion, String cuerpo) {
        return peticion.contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    // ---------- Sin sesión ----------

    @Test
    void laSaludYElLoginSonPublicos() throws Exception {
        mvc.perform(get("/api/salud")).andExpect(status().isOk());

        when(auth.login("ana", "chofer123")).thenReturn(new AuthService.RespuestaLogin("t", Instant.now(),
                new AuthService.Perfil("ana", "Ana Toapanta", Rol.CHOFER, "PBC-5678")));
        mvc.perform(json(post("/api/auth/login"), "{\"usuario\":\"ana\",\"clave\":\"chofer123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usuario.placa").value("PBC-5678"));
    }

    @Test
    void sinTokenResponde401EnJsonConCodigoDeTraza() throws Exception {
        mvc.perform(get("/api/productos").header("X-Trace-Id", "prueba-123"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("X-Trace-Id", "prueba-123"))
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.codigo").value(401))
                .andExpect(jsonPath("$.mensaje").value("Inicia sesión para continuar"))
                .andExpect(jsonPath("$.traza").value("prueba-123"));
    }

    @Test
    void unTokenFalsoResponde401() throws Exception {
        mvc.perform(con(get("/api/productos"), "abc.def.ghi"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensaje", containsString("sesión venció")));
    }

    @Test
    void elLoginSinDatosResponde400() throws Exception {
        mvc.perform(json(post("/api/auth/login"), "{\"usuario\":\"\",\"clave\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles.length()").value(2));
    }

    // ---------- Permisos por rol ----------

    @Test
    void cualquierRolVeElCatalogo() throws Exception {
        for (String token : List.of(admin, bodega, tienda, ana)) {
            mvc.perform(con(get("/api/productos"), token)).andExpect(status().isOk());
        }
    }

    @Test
    void unClienteNoPuedePrepararPedidosNiCambiarStock() throws Exception {
        mvc.perform(json(con(patch("/api/pedidos/7/estado"), tienda), "{\"estado\":\"LISTO\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value(403))
                .andExpect(jsonPath("$.mensaje").value("No tienes permiso para esta acción"))
                .andExpect(jsonPath("$.traza", not(emptyOrNullString())));
        mvc.perform(json(con(put("/api/productos/1/stock"), tienda), "{\"stock\":999}"))
                .andExpect(status().isForbidden());
        verify(pedidos, never()).cambiarEstado(anyLong(), any());
    }

    @Test
    void laBodegaPreparaPedidosPeroNoCompra() throws Exception {
        mvc.perform(json(con(patch("/api/pedidos/7/estado"), bodega), "{\"estado\":\"PREPARANDO\"}"))
                .andExpect(status().isOk());
        mvc.perform(json(con(post("/api/pedidos"), bodega), pedidoValido()))
                .andExpect(status().isForbidden());
    }

    @Test
    void elPedidoQuedaANombreDelUsuarioDelToken() throws Exception {
        mvc.perform(json(con(post("/api/pedidos"), tienda), pedidoValido()))
                .andExpect(status().isCreated());
        verify(pedidos).crear(any(), eq("tienda"));
    }

    @Test
    void elClienteSoloListaSusPedidosYLaBodegaTodos() throws Exception {
        mvc.perform(con(get("/api/pedidos"), tienda)).andExpect(status().isOk());
        verify(pedidos).listar(isNull(), eq("tienda"));

        mvc.perform(con(get("/api/pedidos/7"), tienda)).andExpect(status().isOk());
        verify(pedidos).obtener(7L, "tienda");

        mvc.perform(con(get("/api/pedidos"), bodega)).andExpect(status().isOk());
        verify(pedidos).listar(isNull(), isNull());
    }

    @Test
    void elChoferNoVeLaListaDePedidos() throws Exception {
        mvc.perform(con(get("/api/pedidos"), ana)).andExpect(status().isForbidden());
    }

    // ---------- RPC entre servicios (Sprint 5) ----------

    @Test
    void lasRutasInternasSonSoloParaOtrosServicios() throws Exception {
        mvc.perform(get("/interno/pedidos/para-despacho")).andExpect(status().isUnauthorized());
        for (String persona : List.of(admin, bodega, tienda, ana)) {
            mvc.perform(con(get("/interno/pedidos/para-despacho"), persona)).andExpect(status().isForbidden());
        }
        mvc.perform(con(get("/interno/pedidos/para-despacho"), servicio)).andExpect(status().isOk());
    }

    @Test
    void despachoConfirmaLaSalidaPorRpc() throws Exception {
        mvc.perform(json(con(post("/interno/pedidos/7/en-camino"), servicio),
                "{\"placa\":\"PBC-5678\",\"chofer\":\"Ana\"}")).andExpect(status().isOk());
        verify(pedidos).salirARuta(7L, "PBC-5678", "Ana");
    }

    @Test
    void laBodegaNoPuedeSaltarseAlChofer() throws Exception {
        mvc.perform(json(con(patch("/api/pedidos/7/estado"), bodega), "{\"estado\":\"ENTREGADO\"}"))
                .andExpect(status().isConflict());
        verify(pedidos, never()).cambiarEstado(anyLong(), any());
    }

    @Test
    void lasMetricasSonSoloDelAdministrador() throws Exception {
        mvc.perform(con(get("/api/metricas/concurrencia"), bodega)).andExpect(status().isForbidden());
        mvc.perform(con(get("/api/metricas/concurrencia"), admin)).andExpect(status().isOk());
    }

    @Test
    void yoDevuelveLosDatosDelToken() throws Exception {
        mvc.perform(con(get("/api/auth/yo"), ana))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usuario").value("ana"))
                .andExpect(jsonPath("$.rol").value("CHOFER"))
                .andExpect(jsonPath("$.placa").value("PBC-5678"));
    }

    // ---------- Errores claros (antes eran 500) ----------

    @Test
    void unaRutaQueNoExisteResponde404EnJson() throws Exception {
        mvc.perform(con(get("/api/no-existe"), admin))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value(404));
    }

    @Test
    void unEstadoInventadoResponde400() throws Exception {
        mvc.perform(con(get("/api/pedidos?estado=VOLANDO"), bodega))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje", containsString("estado")));
    }

    private static String pedidoValido() {
        return """
                {"cliente":"Tienda La Esquina","direccion":"Av. Quito","lat":-0.2532,"lon":-79.1718,
                 "items":[{"productoId":1,"cantidad":2}]}""";
    }
}
