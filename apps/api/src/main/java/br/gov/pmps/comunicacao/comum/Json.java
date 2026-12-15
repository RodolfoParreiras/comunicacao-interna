package br.gov.pmps.comunicacao.comum;

import java.io.IOException;
import java.time.Instant;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;

/**
 * Conversor JSON único da aplicação (Singleton). Datas seguem em ISO 8601 UTC com milissegundos,
 * o mesmo formato já consumido pela interface.
 */
public final class Json {

    private static final ObjectMapper INSTANCIA = criar();

    private Json() {
    }

    public static ObjectMapper getInstance() {
        return INSTANCIA;
    }

    private static ObjectMapper criar() {
        SimpleModule datas = new SimpleModule("datas-iso");
        datas.addSerializer(Instant.class, new StdSerializer<>(Instant.class) {
            @Override
            public void serialize(Instant valor, JsonGenerator gerador, SerializerProvider provedor) throws IOException {
                gerador.writeString(Tempo.iso(valor));
            }
        });
        return JsonMapper.builder()
                .addModule(datas)
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build();
    }

    public static String escrever(Object valor) {
        try {
            return INSTANCIA.writeValueAsString(valor);
        } catch (JsonProcessingException erro) {
            throw new IllegalStateException("Falha ao serializar JSON.", erro);
        }
    }

    public static <T> T ler(String json, Class<T> tipo) {
        try {
            return INSTANCIA.readValue(json, tipo);
        } catch (JsonProcessingException erro) {
            throw new IllegalStateException("Falha ao interpretar JSON armazenado.", erro);
        }
    }
}
