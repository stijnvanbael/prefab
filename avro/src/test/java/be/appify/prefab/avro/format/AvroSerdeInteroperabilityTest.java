package be.appify.prefab.avro.format;

import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.format.Wire;
import be.appify.prefab.core.messaging.EventRegistry;
import io.confluent.kafka.schemaregistry.testutil.MockSchemaRegistry;
import io.confluent.kafka.streams.serdes.avro.GenericAvroSerde;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.convert.support.DefaultConversionService;

import java.nio.ByteBuffer;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class AvroSerdeInteroperabilityTest {
    private static final String TOPIC = "interop-orders";
    private static final Schema SCHEMA = new Schema.Parser().parse("""
            {"type":"record","name":"AvroSerdeInteroperabilityTest_OrderCreated","namespace":"interop",
             "fields":[{"name":"id","type":"string"}]}
            """);

    private final DefaultConversionService conversion = new DefaultConversionService();
    private final EventRegistry registry = new EventRegistry();
    private final AvroFormat format = new AvroFormat(conversion, registry);

    AvroSerdeInteroperabilityTest() {
        registry.register(TOPIC, OrderCreated.class, AvroFormat.class);
        format.registerReaderSchema(OrderCreated.class, SCHEMA);
        conversion.addConverter(OrderCreated.class, GenericRecord.class, order -> record(order.id()));
        conversion.addConverter(
                GenericRecord.class, OrderCreated.class,
                record -> new OrderCreated(record.get("id").toString()));
    }

    @AfterEach
    void releaseMockRegistry() {
        MockSchemaRegistry.dropScope("schema-url");
        MockSchemaRegistry.dropScope("explicit-interop");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void exchangesValuesAndSchemaIdsWithExternalSerdeInMockMode(boolean key) {
        var common = Map.<String, Object>of(
                SchemaRegistrySupport.MOCK_SCHEMA_REGISTRY_ENABLED, true,
                SchemaRegistrySupport.SCHEMA_REGISTRY_URL, "mock://mocked");
        var streams = Map.<String, Object>of(
                SchemaRegistrySupport.SCHEMA_REGISTRY_URL, "https://unused.example",
                "normalize.schemas", true);

        exchange(Wire.kafka(common), SchemaRegistrySupport.resolve(common, streams), key);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void exchangesRecordsWithAnExplicitMockUrlOutsideInMemoryMode(boolean key) {
        var common = Map.<String, Object>of(SchemaRegistrySupport.SCHEMA_REGISTRY_URL, "mock://explicit-interop");

        exchange(Wire.kafka(common), SchemaRegistrySupport.resolve(common), key);
    }

    private void exchange(Wire wire, Map<String, Object> settings, boolean key) {
        format.prepare(wire);
        try (var serde = new GenericAvroSerde()) {
            serde.configure(settings, key);
            var fromPrefab = key
                    ? format.encodeKey(new SerializationFormat.EncodeKeyContext(TOPIC, new OrderCreated("prefab"), wire))
                    : format.encode(new SerializationFormat.EncodeContext(TOPIC, new OrderCreated("prefab"), wire)).payload();

            var externalRecord = serde.deserializer().deserialize(TOPIC, fromPrefab);
            assertThat(externalRecord.getSchema()).isEqualTo(SCHEMA);
            assertThat(externalRecord.get("id").toString()).isEqualTo("prefab");

            var fromExternal = serde.serializer().serialize(TOPIC, record("external"));
            var decoded = key
                    ? format.decodeKey(new SerializationFormat.DecodeKeyContext<>(
                    TOPIC, fromExternal,
                    OrderCreated.class, wire))
                    : format.decode(new SerializationFormat.DecodeContext(
                    TOPIC, fromExternal, Map.of(), Optional.empty(),
                    SerializationFormat.Target.of(OrderCreated.class), wire));

            assertThat(decoded).isEqualTo(new OrderCreated("external"));
            assertThat(ByteBuffer.wrap(fromExternal).getInt(1)).isEqualTo(ByteBuffer.wrap(fromPrefab).getInt(1));
        }
    }

    private static GenericRecord record(String id) {
        var record = new GenericData.Record(SCHEMA);
        record.put("id", id);
        return record;
    }

    private record OrderCreated(String id) {
    }
}
