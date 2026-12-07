package com.example.streams;

import io.confluent.kafka.schemaregistry.testutil.MockSchemaRegistry;
import io.confluent.kafka.streams.serdes.avro.GenericAvroSerde;
import java.util.List;
import java.util.Map;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericData;
import org.apache.kafka.common.errors.SerializationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExternalAvroSerdeAcceptanceTest {
    private static final Schema SCHEMA = new Schema.Parser().parse("""
            {"type":"record","name":"ExternalOrder","fields":[{"name":"id","type":"string"}]}
            """);

    @AfterEach
    void releaseRegistries() {
        MockSchemaRegistry.dropScope("schema-url");
        MockSchemaRegistry.dropScope("benchmark-streams-explicit");
    }

    @Test
    void mockModeWinsOverStreamsAndDoesNotMutateKafkaProperties() {
        var properties = new KafkaProperties();
        properties.getProperties().put("prefab.mock-schema-registry.enabled", "true");
        properties.getProperties().put("schema.registry.url", "mock://application-testdriver");
        properties.getStreams().getProperties().put("schema.registry.url", "https://unused.example");
        properties.getStreams().getProperties().put("prefab.mock-schema-registry.enabled", "false");
        var before = List.of(Map.copyOf(properties.getProperties()), Map.copyOf(properties.getStreams().getProperties()),
                Map.copyOf(properties.getProducer().getProperties()), Map.copyOf(properties.getConsumer().getProperties()));

        exchange(properties, "mock://schema-url");

        assertThat(List.of(properties.getProperties(), properties.getStreams().getProperties(),
                properties.getProducer().getProperties(), properties.getConsumer().getProperties()))
                .isEqualTo(before);
    }

    @Test
    void streamsExplicitUrlWinsOutsideMockMode() {
        var properties = new KafkaProperties();
        properties.getProperties().put("schema.registry.url", "https://unused.example");
        properties.getStreams().getProperties().put("schema.registry.url", "mock://benchmark-streams-explicit");

        exchange(properties, "mock://benchmark-streams-explicit");
    }

    @Test
    void preservesSerializerOptions() {
        var properties = new KafkaProperties();
        properties.getProperties().put("prefab.mock-schema-registry.enabled", "true");
        properties.getStreams().getProperties().put("auto.register.schemas", "false");
        var record = new GenericData.Record(SCHEMA);
        record.put("id", "unregistered");

        try (var serde = ExternalAvroSerdeFactory.create(properties)) {
            assertThatThrownBy(() -> serde.serializer().serialize("unregistered-orders", record))
                    .isInstanceOf(SerializationException.class);
        }
    }

    @Test
    void missingConfigurationFailsClearly() {
        assertThatThrownBy(() -> ExternalAvroSerdeFactory.create(new KafkaProperties()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("schema.registry.url");
    }

    private static void exchange(KafkaProperties properties, String expectedUrl) {
        try (var expected = new GenericAvroSerde(); var actual = ExternalAvroSerdeFactory.create(properties)) {
            expected.configure(Map.of("schema.registry.url", expectedUrl), false);
            var record = new GenericData.Record(SCHEMA);
            record.put("id", "shared");

            var fromExpected = expected.serializer().serialize("external-orders", record);
            assertThat(actual.deserializer().deserialize("external-orders", fromExpected).get("id").toString())
                    .isEqualTo("shared");
            var fromActual = actual.serializer().serialize("external-orders", record);
            assertThat(expected.deserializer().deserialize("external-orders", fromActual).get("id").toString())
                    .isEqualTo("shared");
            assertThat(fromActual).isEqualTo(fromExpected);
        }
    }
}
