package be.appify.prefab.streams.pubsub;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.core.kafka.EventRegistry;
import be.appify.prefab.core.pubsub.PubSubSerializer;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.core.convert.support.DefaultConversionService;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Spring Kafka and the Confluent serdes are optional dependencies of prefab-core, and this module has neither on its
 * classpath: the built-in formats must work on Pub/Sub without them.
 */
class FormatsWithoutKafkaTest {

    @Test
    void builtInFormatsEncodeWithoutKafkaOnTheClasspath() {
        var registry = new EventRegistry();
        registry.register("greetings", Greeting.class, JsonFormat.class);
        var formats = SerializationFormats.of(new JsonFormat(JsonMapper.builder().build()),
                new AvroFormat(new DefaultConversionService(), registry));

        var encoded = new PubSubSerializer(formats, registry).encode("greetings", new Greeting("hello"));

        assertThat(new String(encoded.payload(), StandardCharsets.UTF_8)).isEqualTo("{\"text\":\"hello\"}");
        assertThat(encoded.metadata()).containsEntry("prefab-content-type", "application/json");
    }

    private record Greeting(String text) {
    }
}
