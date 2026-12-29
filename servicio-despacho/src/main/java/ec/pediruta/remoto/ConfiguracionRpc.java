package ec.pediruta.remoto;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.pediruta.comun.FiltroTraza;
import ec.pediruta.despacho.DespachoInvalidoException;
import ec.pediruta.seguridad.TokenServicio;
import feign.FeignException;
import feign.RequestInterceptor;
import feign.Response;
import feign.codec.ErrorDecoder;
import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;

import java.io.IOException;
import java.io.InputStream;

/** Se aplica solo al cliente Feign (sin @Configuration, para que no afecte al resto). */
public class ConfiguracionRpc {

    /** Cada llamada lleva el token del servicio y el código de traza de la petición original. */
    @Bean
    public RequestInterceptor identificar(TokenServicio token) {
        return peticion -> {
            peticion.header("Authorization", "Bearer " + token.actual());
            String traza = MDC.get(FiltroTraza.CLAVE);
            if (traza != null) {
                peticion.header(FiltroTraza.ENCABEZADO, traza);
            }
        };
    }

    /** Un 409 de Pedidos ("ya no está disponible") le llega al chofer con su mensaje original. */
    @Bean
    public ErrorDecoder errores(ObjectMapper json) {
        return (metodo, respuesta) -> respuesta.status() == 409
                ? new DespachoInvalidoException(mensaje(respuesta, json))
                : FeignException.errorStatus(metodo, respuesta);
    }

    private static String mensaje(Response respuesta, ObjectMapper json) {
        if (respuesta.body() != null) {
            try (InputStream cuerpo = respuesta.body().asInputStream()) {
                JsonNode nodo = json.readTree(cuerpo);
                if (nodo.hasNonNull("mensaje")) {
                    return nodo.get("mensaje").asText();
                }
            } catch (IOException e) {
                // sin mensaje legible: se usa el genérico
            }
        }
        return "El pedido ya no está disponible";
    }
}
