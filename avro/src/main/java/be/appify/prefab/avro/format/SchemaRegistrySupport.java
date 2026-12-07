package be.appify.prefab.avro.format;

import be.appify.prefab.core.api.PrefabApi;
import be.appify.prefab.core.diagnostics.PrefabConfigurationException;

import java.util.HashMap;
import java.util.Map;

/**
 * Resolves Confluent Schema Registry settings for Prefab and external Avro serializers and serdes.
 *
 * <p>Explicit URLs are preserved unless tests opt into the in-memory registry via
 * {@value #MOCK_SCHEMA_REGISTRY_ENABLED}. Mock opt-in always wins and uses Prefab's scope, even when a scoped
 * client setting supplies another URL or disables the flag. Resolution never modifies the supplied maps.
 */
@PrefabApi
public final class SchemaRegistrySupport {

    /**
     * Kafka client property that points Confluent serializers/deserializers at the schema registry.
     */
    public static final String SCHEMA_REGISTRY_URL = "schema.registry.url";

    /**
     * Kafka client property that explicitly enables the in-memory mock registry.
     *
     * <p>Set it through {@code spring.kafka.properties.prefab.mock-schema-registry.enabled=true} or a
     * producer/consumer/streams-scoped equivalent, and only for tests.
     */
    public static final String MOCK_SCHEMA_REGISTRY_ENABLED = "prefab.mock-schema-registry.enabled";

    /**
     * The URL that selects Confluent's in-memory mock registry.
     */
    public static final String MOCK_SCHEMA_REGISTRY_URL = "mock://schema-url";

    private SchemaRegistrySupport() {
    }

    /**
     * Resolves an already merged Kafka client configuration for a Confluent serializer or serde.
     *
     * @param clientProperties the client configuration, including unrelated serializer options
     * @return an independent mutable copy with an effective registry URL
     * @throws PrefabConfigurationException if neither a nonblank URL nor mock opt-in is configured
     */
    public static Map<String, Object> resolve(Map<String, ?> clientProperties) {
        return resolve(clientProperties, Map.of());
    }

    /**
     * Resolves common and client-scoped settings, for example KafkaProperties' shared and Streams property maps.
     *
     * <p>Scoped settings override common settings. The exception is explicit mock opt-in: a boolean {@code true}
     * or case-insensitive string {@code "true"} in either map forces {@value #MOCK_SCHEMA_REGISTRY_URL} and keeps
     * the effective mock flag enabled. A scoped false flag cannot disable common mock opt-in. Without mock opt-in,
     * the effective URL must be nonblank; a blank scoped URL does not fall back to a common URL.
     *
     * @param commonProperties common Kafka settings
     * @param scopedProperties producer, consumer or Streams settings (or a built client configuration)
     * @return an independent mutable copy retaining all unrelated effective settings
     * @throws PrefabConfigurationException if neither a nonblank URL nor mock opt-in is configured
     */
    public static Map<String, Object> resolve(Map<String, ?> commonProperties, Map<String, ?> scopedProperties) {
        var properties = new HashMap<String, Object>(commonProperties);
        properties.putAll(scopedProperties);
        if (mockEnabled(commonProperties) || mockEnabled(scopedProperties)) {
            properties.put(MOCK_SCHEMA_REGISTRY_ENABLED, true);
            properties.put(SCHEMA_REGISTRY_URL, MOCK_SCHEMA_REGISTRY_URL);
            return properties;
        }
        var url = properties.get(SCHEMA_REGISTRY_URL);
        if (url != null && !url.toString().isBlank()) {
            return properties;
        }
        throw new PrefabConfigurationException(
                "Missing Kafka property '%s' for AVRO event serialization.".formatted(SCHEMA_REGISTRY_URL),
                "Configure a schema registry URL (spring.kafka.properties.%s) before starting the application. "
                        .formatted(SCHEMA_REGISTRY_URL)
                        + "For tests only, explicitly opt into the in-memory mock registry with "
                        + "'spring.kafka.properties.%s=true' (or the producer/consumer/streams-scoped equivalent)."
                        .formatted(MOCK_SCHEMA_REGISTRY_ENABLED));
    }

    private static boolean mockEnabled(Map<String, ?> properties) {
        var mock = properties.get(MOCK_SCHEMA_REGISTRY_ENABLED);
        return mock != null && Boolean.parseBoolean(mock.toString());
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
