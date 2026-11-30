package be.appify.prefab.streams.topology;

import be.appify.prefab.streams.StatefulStreamProcessor;
import be.appify.prefab.streams.StreamRecord;
import be.appify.prefab.streams.testformat.Alert;
import be.appify.prefab.streams.testformat.Reading;
import be.appify.prefab.streams.testformat.Tally;
import be.appify.prefab.streams.testing.TopologyTestHarness;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A format that Prefab does not know works for the values of source and sink topics and for state, on the Kafka
 * backend and on the in-process engine, without any format-specific code in Prefab Streams.
 */
class CustomFormatTopologyTest {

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

    @ParameterizedTest
    @ValueSource(strings = {"kafka", "in-process"})
    void sourceAndSinkValuesRoundTripInTheCustomFormat(String backend) {
        var harness = TopologyTestHarness.create(backend, "custom-format", false);
        harness.streams().from(Reading.class)
                .filter(reading -> reading.celsius() > 30)
                .map(reading -> new Alert(reading.id(), "hot"))
                .to(Alert.class);

        try (var topology = harness.start()) {
            topology.input(Reading.class)
                    .send(new Reading("a", 21))
                    .send(new Reading("b", 35));

            assertThat(topology.output(Alert.class).values()).containsExactly(new Alert("b", "hot"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"kafka", "in-process"})
    void stateOfATypeThatSelectsTheFormatSurvivesTheStore(String backend) {
        var harness = TopologyTestHarness.create(backend, "custom-format-state", false);
        harness.streams().from(Reading.class).process(new TallyProcessor()).to(Alert.class);

        try (var topology = harness.start()) {
            topology.input(Reading.class)
                    .send(new Reading("a", 21))
                    .send(new Reading("a", 22))
                    .send(new Reading("b", 23));

            assertThat(topology.output(Alert.class).values())
                    .containsExactly(new Alert("a", "reading-1"), new Alert("a", "reading-2"),
                            new Alert("b", "reading-1"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"kafka"})
    void theKafkaBackendWritesTheCustomFormatToTheTopic(String backend) {
        var harness = TopologyTestHarness.create(backend, "custom-format-bytes", false);
        harness.streams().from(Reading.class).map(reading -> new Alert(reading.id(), "seen")).to(Alert.class);

        try (var topology = harness.start()) {
            topology.input(Reading.class).send(new Reading("a", 21));

            assertThat(topology.output("custom-format-bytes-alert").values())
                    .singleElement()
                    .satisfies(bytes -> assertThat(new String(bytes, StandardCharsets.UTF_8))
                            .isEqualTo("id=a\nlevel=seen\n"));
        }
    }
}
