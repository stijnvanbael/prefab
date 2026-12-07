package be.appify.prefab.avro.format;

import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.messaging.EventRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AvroFormatSchemaRegistryTest {

    @Test
    void avroClientPropertiesFailsFastWithoutSchemaRegistryUrl() {
        var eventRegistry = new EventRegistry();
        eventRegistry.register("orders", OrderCreated.class, AvroFormat.class);
        eventRegistry.register("audit", AvroFormat.class);

        assertThatThrownBy(() -> new AvroFormat(null, eventRegistry).clientProperties(Map.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("schema.registry.url")
                .hasMessageContaining("orders")
                .hasMessageContaining(OrderCreated.class.getName())
                .hasMessageContaining("audit")
                .hasMessageContaining(SchemaRegistrySupport.MOCK_SCHEMA_REGISTRY_ENABLED);
    }

    @Test
    void avroClientPropertiesUsesMockRegistryOnlyAfterExplicitOptIn() {
        var eventRegistry = new EventRegistry();
        eventRegistry.register("orders", OrderCreated.class, AvroFormat.class);

        var properties = new AvroFormat(null, eventRegistry).clientProperties(
                Map.of(SchemaRegistrySupport.MOCK_SCHEMA_REGISTRY_ENABLED, "true"));

        assertThat(properties).containsEntry(
                SchemaRegistrySupport.SCHEMA_REGISTRY_URL,
                "mock://schema-url");
    }

    @Test
    void avroClientPropertiesLeavesJsonOnlyConfigurationUntouched() {
        var eventRegistry = new EventRegistry();
        eventRegistry.register("orders", OrderCreated.class, JsonFormat.class);

        var properties = new AvroFormat(null, eventRegistry).clientProperties(Map.of());

        assertThat(properties).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://registry.example", "mock://explicit-testdriver"})
    void avroClientPropertiesPreservesExplicitRegistryConfiguration(String url) {
        var registry = new EventRegistry();
        registry.register("orders", OrderCreated.class, AvroFormat.class);
        var input = Map.<String, Object>of(SchemaRegistrySupport.SCHEMA_REGISTRY_URL, url,
                SchemaRegistrySupport.MOCK_SCHEMA_REGISTRY_ENABLED, false, "auto.register.schemas", false);

        assertThat(new AvroFormat(null, registry).clientProperties(input))
                .containsExactlyInAnyOrderEntriesOf(input);
    }

    @Test
    void avroClientPropertiesUsesTheSharedResolverWithoutMutatingInput() {
        var registry = new EventRegistry();
        registry.register("orders", OrderCreated.class, AvroFormat.class);
        var input = Map.<String, Object>of(
                SchemaRegistrySupport.SCHEMA_REGISTRY_URL, "https://unused.example",
                SchemaRegistrySupport.MOCK_SCHEMA_REGISTRY_ENABLED, true, "auto.register.schemas", false);

        assertThat(new AvroFormat(null, registry).clientProperties(input))
                .containsExactlyInAnyOrderEntriesOf(SchemaRegistrySupport.resolve(input));
        assertThat(input).containsEntry(SchemaRegistrySupport.SCHEMA_REGISTRY_URL, "https://unused.example");
    }

    private record OrderCreated(String id) {
    }
}
