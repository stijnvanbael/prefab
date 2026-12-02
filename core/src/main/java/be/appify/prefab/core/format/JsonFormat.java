package be.appify.prefab.core.format;

import be.appify.prefab.core.api.PrefabApi;
import be.appify.prefab.core.domain.TypedEvent;
import be.appify.prefab.core.evolution.EventEvolutionModule;
import java.nio.charset.StandardCharsets;
import org.springframework.kafka.support.JacksonMapperUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The JSON format, the default format of Prefab events.
 *
 * <p>Payloads are UTF-8 JSON documents. On Kafka they are written and read with Spring Kafka's JSON mapper, as before
 * the format contract existed; on the other transports and for Prefab Streams keys the application's mapper is used.
 */
@PrefabApi
public class JsonFormat implements SerializationFormat {
    /** The media type of the format. */
    public static final String CONTENT_TYPE = "application/json";

    private final JsonMapper applicationMapper;

    /**
     * Constructs the format with the application's mapper.
     *
     * @param applicationMapper the mapper used outside Kafka and for Prefab Streams keys
     */
    public JsonFormat(JsonMapper applicationMapper) {
        this.applicationMapper = applicationMapper;
    }

    /**
     * Constructs the format with Spring Kafka's mapper as application mapper. Needs Spring Kafka on the classpath, so
     * use {@link #JsonFormat(JsonMapper)} outside Kafka applications.
     */
    public JsonFormat() {
        this(KafkaMappers.READER);
    }

    @Override
    public String contentType() {
        return CONTENT_TYPE;
    }

    @Override
    public boolean binary() {
        return false;
    }

    @Override
    public Encoded encode(String topic, Object publication, Wire wire) {
        var value = publication instanceof TypedEvent<?> typed ? typed.value() : publication;
        var mapper = wire.transport() == Wire.Transport.KAFKA ? KafkaMappers.WRITER : applicationMapper;
        return Encoded.of(mapper.writeValueAsBytes(value));
    }

    @Override
    public Payload read(DecodeContext context) {
        var mapper = context.wire().transport() == Wire.Transport.KAFKA ? KafkaMappers.READER : applicationMapper;
        return new JsonPayload(mapper, context);
    }

    @Override
    public byte[] encodeKey(String topic, Object key, Wire wire) {
        return applicationMapper.writeValueAsBytes(key);
    }

    @Override
    public <K> K decodeKey(String topic, byte[] bytes, Class<K> keyType, Wire wire) {
        return applicationMapper.readValue(bytes, keyType);
    }

    /**
     * The mappers of the Kafka wire. Spring Kafka is an optional dependency of {@code prefab-core}, so these live in
     * a holder class that is only loaded when a Kafka payload is encoded or decoded.
     */
    private static final class KafkaMappers {
        static final JsonMapper WRITER = JacksonMapperUtils.enhancedJsonMapper();
        static final JsonMapper READER = JacksonMapperUtils.enhancedJsonMapper().rebuild()
                .addModule(new EventEvolutionModule()).build();

        private KafkaMappers() {
        }
    }

    private record JsonPayload(JsonMapper mapper, DecodeContext context) implements Payload {
        @Override
        public Target target() {
            return context.target();
        }

        @Override
        public Object value() {
            var javaType = switch (context.target()) {
                case Target.ForClass forClass -> mapper.constructType(forClass.type());
                case Target.ForBinding forBinding -> mapper.constructType(forBinding.binding().type());
            };
            return mapper.readValue(context.payload(), javaType);
        }

        @Override
        public JsonNode tree() {
            return mapper.readTree(new String(context.payload(), StandardCharsets.UTF_8));
        }
    }
}
