package ec.pediruta.despacho;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.pediruta.remoto.PedidoRemoto;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.List;

/** Los productos del pedido se guardan como texto JSON: aquí solo se muestran, no se consultan. */
@Converter
public class ItemsJson implements AttributeConverter<List<PedidoRemoto.Item>, String> {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Override
    public String convertToDatabaseColumn(List<PedidoRemoto.Item> items) {
        try {
            return JSON.writeValueAsString(items == null ? List.of() : items);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Items inválidos", e);
        }
    }

    @Override
    public List<PedidoRemoto.Item> convertToEntityAttribute(String texto) {
        try {
            return texto == null ? List.of() : JSON.readValue(texto, new TypeReference<>() {
            });
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Items inválidos", e);
        }
    }
}
