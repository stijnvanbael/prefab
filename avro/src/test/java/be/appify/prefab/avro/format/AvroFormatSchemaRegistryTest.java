package be.appify.prefab.avro.format;

import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.messaging.EventRegistry;
import java.util.Map;
import org.junit.jupiter.api.Test;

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

    private record OrderCreated(String id) {
    }
}
