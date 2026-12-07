package be.appify.prefab.core.format;

import be.appify.prefab.core.api.PrefabApi;
import be.appify.prefab.core.domain.TypedEvent;
import be.appify.prefab.core.evolution.EventEvolutionModule;
import java.nio.charset.StandardCharsets;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * The JSON format, the default format of Prefab events.
 *
 * <p>Payloads are UTF-8 JSON documents. On Kafka they are written and read with a mapper configured like Spring
 * Kafka's JSON mapper, as before the format contract existed; on the other transports and for Prefab Streams keys the
 * application's mapper is used.
 */
@PrefabApi
public final class JsonFormat implements SerializationFormat {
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
     * Constructs the format with the Kafka mapper as application mapper.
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
    public Encoded encode(EncodeContext context) {
        var value = context.publication() instanceof TypedEvent<?> typed ? typed.value() : context.publication();
        var mapper = onKafka(context.wire()) ? KafkaMappers.WRITER : applicationMapper;
        return Encoded.of(mapper.writeValueAsBytes(value));
    }

    @Override
    public Payload read(DecodeContext context) {
        var mapper = onKafka(context.wire()) ? KafkaMappers.READER : applicationMapper;
        return new JsonPayload(mapper, context);
    }

    @Override
    public byte[] encodeKey(EncodeKeyContext context) {
        return applicationMapper.writeValueAsBytes(context.key());
    }

    @Override
    public <K> K decodeKey(DecodeKeyContext<K> context) {
        return applicationMapper.readValue(context.bytes(), context.keyType());
    }

    private static boolean onKafka(Wire wire) {
        return Wire.Transport.KAFKA.equals(wire.transport());
    }

    /**
     * The mappers of the Kafka wire. {@code prefab-core} has no dependency on Spring Kafka, so the mapper is built
     * with the settings of Spring Kafka's {@code JacksonMapperUtils.enhancedJsonMapper()}: every module on the
     * classpath, lenient on unknown properties, no default view inclusion and failing on empty beans. Only the MIME type
     * module of Spring Kafka, which serves Kafka header mapping, is left out.
     */
    private static final class KafkaMappers {
        static final JsonMapper WRITER = enhancedJsonMapper();
        static final JsonMapper READER = enhancedJsonMapper().rebuild()
                .addModule(new EventEvolutionModule()).build();

        private static JsonMapper enhancedJsonMapper() {
            return JsonMapper.builder()
                    .findAndAddModules(JsonFormat.class.getClassLoader())
                    .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .disable(MapperFeature.DEFAULT_VIEW_INCLUSION)
                    .enable(SerializationFeature.FAIL_ON_EMPTY_BEANS)
                    .build();
        }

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
