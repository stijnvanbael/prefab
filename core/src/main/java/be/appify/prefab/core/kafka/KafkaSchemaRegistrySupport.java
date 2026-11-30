package be.appify.prefab.core.kafka;

import org.springframework.boot.kafka.autoconfigure.KafkaProperties;

/**
 * Kafka client properties for the schema registry of the Avro format.
 *
 * <p>The Avro format requires a real schema registry whenever an Avro Kafka registration is present. Tests that
 * intentionally avoid an external registry may explicitly opt into Confluent's in-memory mock registry via
 * {@value #MOCK_SCHEMA_REGISTRY_ENABLED}. The validation itself lives in
 * {@link be.appify.prefab.avro.format.AvroFormat#clientProperties(java.util.Map)}.
 */
public final class KafkaSchemaRegistrySupport {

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

    private KafkaSchemaRegistrySupport() {
    }

    /**
     * Enables the in-memory mock schema registry for test helpers that construct Kafka properties directly.
     *
     * @param kafkaProperties the properties object to update
     */
    public static void enableMockSchemaRegistry(KafkaProperties kafkaProperties) {
        kafkaProperties.getProperties().put(MOCK_SCHEMA_REGISTRY_ENABLED, Boolean.TRUE.toString());
    }
}
