package be.appify.prefab.streams.kafka;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.StreamState;
import be.appify.prefab.core.domain.Keyed;
import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.kafka.DynamicDeserializer;
import be.appify.prefab.kafka.DynamicSerializer;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.versioning.EventMigrator;
import be.appify.prefab.streams.StatefulStreamProcessor;
import be.appify.prefab.streams.StreamRecord;
import be.appify.prefab.streams.TypeReference;
import be.appify.prefab.streams.testformat.Alert;
import be.appify.prefab.streams.testformat.Reading;
import be.appify.prefab.streams.testformat.Tally;
import be.appify.prefab.streams.testformat.TextRecordFormat;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Properties;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.streams.StreamsBuilder;
import org.apache.kafka.streams.StreamsConfig;
import org.apache.kafka.streams.TopologyTestDriver;
import org.junit.jupiter.api.Test;
import org.springframework.boot.kafka.autoconfigure.KafkaConfigBuilder;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.core.convert.support.DefaultConversionService;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** {@code @StreamState(format = ...)} on Kafka state stores, changelog topics and global stores. */
class StreamStateFormatTest {
    private static final String APP_ID = "state-format";

    /** Sits next to a JSON topic: an event in JSON that selects another format for its state. */
    @Event(topic = "profiles")
    @StreamState(format = TextRecordFormat.class)
    record Profile(String id, String tier) implements Keyed<String> {
        @Override
        public String key() {
            return id;
        }
    }

    static class TallyProcessor extends StatefulStreamProcessor<String, Reading, String, Alert> {
        TallyProcessor() {
            super(Tally.class);
        }

        @Override
        public void process(StreamRecord<String, Reading> streamRecord) {
            var tally = store(Tally.class).putOrUpdate(
                    streamRecord.key(),
                    () -> new Tally(streamRecord.key(), 1),
                    existing -> new Tally(existing.id(), existing.readings() + 1));
            forward(tally.key(), new Alert(tally.id(), "reading-" + tally.readings()));
        }
    }

    private final EventRegistry registry = new EventRegistry();
    private final StreamsBuilder builder = new StreamsBuilder();
    private final SerializationFormats formats =
            SerializationFormats.of(new JsonFormat(JsonMapper.builder().build()), new TextRecordFormat());
    private final KafkaProperties kafkaProperties = new KafkaProperties();
    private final KafkaPrefabStreams streams = new KafkaPrefabStreams(
            builder,
            new KafkaTopicResolver(registry),
            new DynamicSerializer(kafkaProperties, formats, registry),
            new DynamicDeserializer(kafkaProperties, formats, registry, EventMigrator.none()),
            JsonMapper.builder().build(),
            new DefaultConversionService(),
            KafkaConfigBuilder.of(kafkaProperties).producer().build());

    @SuppressWarnings("deprecation")
    private TopologyTestDriver driver() {
        var properties = new Properties();
        properties.put(StreamsConfig.APPLICATION_ID_CONFIG, APP_ID);
        properties.put(StreamsConfig.BOOTSTRAP_SERVERS_CONFIG, "dummy:9092");
        properties.put(StreamsConfig.PROCESSING_EXCEPTION_HANDLER_GLOBAL_ENABLED_CONFIG, true);
        return new TopologyTestDriver(builder.build(), properties);
    }

    @Test
    void theStoreAndItsChangelogUseTheFormatThatTheStateTypeSelects() {
        registry.register("readings", Reading.class, TextRecordFormat.class);
        registry.register("alerts", Alert.class, TextRecordFormat.class);
        streams.from(Reading.class).process(new TallyProcessor()).to(Alert.class);

        try (var driver = driver()) {
            // Source keys use the shared key shape (a String key is a JSON string), whatever the format of the value.
            var input = driver.createInputTopic("readings", new ByteArraySerializer(), new ByteArraySerializer());
            var key = "\"a\"".getBytes(StandardCharsets.UTF_8);
            input.pipeInput(key, "id=a\ncelsius=21\n".getBytes(StandardCharsets.UTF_8));
            input.pipeInput(key, "id=a\ncelsius=22\n".getBytes(StandardCharsets.UTF_8));
            var output = driver.createOutputTopic("alerts", new StringDeserializer(), new ByteArrayDeserializer());

            assertThat(output.readValuesToList()).extracting(bytes -> new String(bytes, StandardCharsets.UTF_8))
                    .containsExactly("id=a\nlevel=reading-1\n", "id=a\nlevel=reading-2\n");
        }

        assertThat(registry.topicsWithFormat(TextRecordFormat.class))
                .anyMatch(topic -> topic.startsWith(APP_ID) && topic.endsWith("tally-changelog"));
        assertThat(registry.hasTopicForType(Tally.class))
                .as("the state type is not registered for its changelog topic").isFalse();
    }

    @Test
    void stateWithoutTheAnnotationIsStillJson() {
        registry.register("readings", Reading.class, TextRecordFormat.class);

        streams.createStore(TypeReference.of(Reading.class));

        assertThat(registry.contains("%s-%s-changelog".formatted(APP_ID,
                KafkaPrefabStreams.toStoreName(Reading.class.getName())))).isFalse();
    }

    @Test
    void aGlobalStoreRebuiltFromAJsonTopicRejectsAConflictingStateFormat() {
        registry.register("profiles", Profile.class, JsonFormat.class);

        assertThatThrownBy(() -> streams.globalStore("profiles", Profile.class, Profile.class, profile -> profile))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("rebuilt from topic 'profiles'")
                .hasMessageContaining("JsonFormat")
                .hasMessageContaining("TextRecordFormat");
    }

    @Test
    void aGlobalStoreRebuiltFromATopicInTheSameFormatIsAccepted() {
        registry.register("profiles", Profile.class, TextRecordFormat.class);

        var store = streams.globalStore("profiles", Profile.class, Profile.class, profile -> profile);

        assertThat(store).isNotNull();
    }

    @Test
    void stateFormatKeysAreWrittenByTheFormatOnceTheChangelogIsKnown() {
        var state = new StateFormat<>(Tally.class, TextRecordFormat.class, formats, registry, Map.of());
        var keys = state.registeringKeys(new JsonKeySerde<>(String.class, registry, formats, Map.of()));

        var bytes = keys.serializer().serialize("app-tally-changelog", "a");

        assertThat(new String(bytes, StandardCharsets.UTF_8)).isEqualTo("a");
        assertThat(keys.deserializer().deserialize("app-tally-changelog", bytes)).isEqualTo("a");
        assertThat(state.valueSerde().serializer().serialize("app-tally-changelog", new Tally("a", 2)))
                .isEqualTo("id=a\nreadings=2\n".getBytes(StandardCharsets.UTF_8));
        assertThat(registry.format("app-tally-changelog")).isEqualTo(TextRecordFormat.class);
    }

    @Test
    void aChangelogRegisteredInAnotherFormatIsAConflict() {
        registry.register("app-tally-changelog", JsonFormat.class);
        var state = new StateFormat<>(Tally.class, TextRecordFormat.class, formats, registry, Map.of());

        assertThatThrownBy(() -> state.valueSerde().serializer().serialize("app-tally-changelog", new Tally("a", 2)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("@StreamState selects");
    }
}
