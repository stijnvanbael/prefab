package be.appify.prefab.streams.pubsub;

import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.pubsub.PubSubSerializer;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JSON events must work on Pub/Sub without Kafka, Avro, or Confluent serdes on the classpath.
 */
class FormatsWithoutKafkaTest {

    @Test
    void jsonEncodesWithoutKafkaOrAvroOnTheClasspath() {
        var registry = new EventRegistry();
        registry.register("greetings", Greeting.class, JsonFormat.class);
        var formats = SerializationFormats.of(new JsonFormat(JsonMapper.builder().build()));

        var encoded = new PubSubSerializer(formats, registry).encode("greetings", new Greeting("hello"));

        assertThat(new String(encoded.payload(), StandardCharsets.UTF_8)).isEqualTo("{\"text\":\"hello\"}");
        assertThat(encoded.metadata()).containsEntry("prefab-content-type", "application/json");
    }

    private record Greeting(String text) {
    }
}
