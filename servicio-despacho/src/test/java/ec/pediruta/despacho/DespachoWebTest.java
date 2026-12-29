package ec.pediruta.despacho;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import ec.pediruta.comun.ReintentoOptimista;
import ec.pediruta.seguridad.ConfiguracionSeguridad;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.function.Supplier;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Este servicio acepta el token que emitió Pedidos y aplica las reglas del chofer. */
@WebMvcTest(controllers = {DespachoController.class, FlotaController.class})
@Import(ConfiguracionSeguridad.class)
class DespachoWebTest {

    @Autowired
    private MockMvc mvc;
    @Value("${pediruta.seguridad.secreto}")
    private String secreto;

    @MockitoBean
    private DespachoService despachos;
    @MockitoBean
    private ReintentoOptimista reintento;

    private String admin;
    private String tienda;
    private String ana;

    @BeforeEach
    void preparar() {
        admin = token("admin", "ADMIN", null);
        tienda = token("tienda", "CLIENTE", null);
        ana = token("ana", "CHOFER", "PBC-5678");
        when(reintento.ejecutar(any())).thenAnswer(i -> ((Supplier<?>) i.getArgument(0)).get());
    }

    /** Igual que el token que entrega el login del servicio de Pedidos. */
    private String token(String usuario, String rol, String placa) {
        var clave = new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        JwtClaimsSet.Builder datos = JwtClaimsSet.builder().issuer("pediruta").subject(usuario)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600))
                .claim("rol", rol).claim("nombre", usuario);
        if (placa != null) {
            datos.claim("placa", placa);
        }
        return new NimbusJwtEncoder(new ImmutableSecret<>(clave)).encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), datos.build())).getTokenValue();
    }

    private static MockHttpServletRequestBuilder con(MockHttpServletRequestBuilder peticion, String token) {
        return peticion.header("Authorization", "Bearer " + token);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder peticion, String cuerpo) {
        return peticion.contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    @Test
    void sinTokenOConRolClienteNoSeEntra() throws Exception {
        mvc.perform(get("/api/camiones")).andExpect(status().isUnauthorized());
        mvc.perform(con(get("/api/camiones"), tienda)).andExpect(status().isForbidden());
    }

    @Test
    void unChoferNoPuedeAceptarUnPedidoParaOtroCamion() throws Exception {
        mvc.perform(json(con(post("/api/despachos/5/aceptar"), ana), "{\"placa\":\"PBA-1234\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensaje", containsString("propio camión (PBC-5678)")));
        verify(despachos, never()).aceptar(anyLong(), anyString());
    }

    @Test
    void unChoferAceptaConSuPropiaPlaca() throws Exception {
        mvc.perform(json(con(post("/api/despachos/5/aceptar"), ana), "{\"placa\":\"pbc-5678\"}"))
                .andExpect(status().isOk());
        verify(despachos).aceptar(5L, "pbc-5678");
    }

    @Test
    void elTurnoYLaOfertaSonSoloDelPropioCamion() throws Exception {
        mvc.perform(json(con(put("/api/camiones/PBA-1234/turno"), ana), "{\"enTurno\":true}"))
                .andExpect(status().isForbidden());
        mvc.perform(con(get("/api/camiones/PBA-1234/ruta"), ana)).andExpect(status().isForbidden());
        mvc.perform(con(get("/api/camiones/PBA-1234/despacho"), ana))
                .andExpect(status().isForbidden());
        mvc.perform(con(get("/api/camiones/PBC-5678/despacho"), ana))
                .andExpect(status().isNoContent());
    }

    @Test
    void elAdministradorPuedeOperarCualquierCamion() throws Exception {
        mvc.perform(json(con(put("/api/camiones/PBA-1234/turno"), admin), "{\"enTurno\":true}"))
                .andExpect(status().isOk());
    }
}
