package be.appify.prefab.avro.format;

import java.util.Map;

/**
 * Kafka client properties for the schema registry of the Avro format.
 *
 * <p>The Avro format requires a real schema registry whenever an Avro Kafka registration is present. Tests that
 * intentionally avoid an external registry may explicitly opt into Confluent's in-memory mock registry via
 * {@value #MOCK_SCHEMA_REGISTRY_ENABLED}. The validation itself lives in
 * {@code AvroFormat.clientProperties(...)}.
 */
public final class SchemaRegistrySupport {

    /** Kafka client property that points Confluent serializers/deserializers at the schema registry. */
    public static final String SCHEMA_REGISTRY_URL = "schema.registry.url";

    /**
     * Kafka client property that explicitly enables the in-memory mock registry.
     *
     * <p>Set it through {@code spring.kafka.properties.prefab.mock-schema-registry.enabled=true} or a
     * producer/consumer/streams-scoped equivalent, and only for tests.
     */
    public static final String MOCK_SCHEMA_REGISTRY_ENABLED = "prefab.mock-schema-registry.enabled";

    /** The URL that selects Confluent's in-memory mock registry. */
    public static final String MOCK_SCHEMA_REGISTRY_URL = "mock://schema-url";

    private SchemaRegistrySupport() {
    }

    /**
     * Enables the in-memory mock schema registry for test helpers that construct Kafka properties directly.
     *
     * @param kafkaProperties the Kafka client properties to update, for example {@code KafkaProperties#getProperties()}
     */
    public static void enableMockSchemaRegistry(Map<String, String> kafkaProperties) {
        kafkaProperties.put(MOCK_SCHEMA_REGISTRY_ENABLED, Boolean.TRUE.toString());
    }
}
