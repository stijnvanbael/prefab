package eventsonly;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.format.Wire;
import be.appify.prefab.test.conformance.AvroConformanceFixture;
import be.appify.prefab.test.conformance.TemporalComparators;
import eventsonly.infrastructure.avro.GenericRecordToTimestampedEventConverter;
import eventsonly.infrastructure.avro.TimestampedEventReaderSchemaRegistrar;
import eventsonly.infrastructure.avro.TimestampedEventToGenericRecordConverter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * An Avro event with an {@code Instant}: the generated conformance tests of this module ({@code
 * TimestampedEventEventFormatConformanceTest}) round-trip a value from the generated Mother. These tests do not
 * depend on the precision of the clock of the machine that runs them: they use an instant with nanosecond digits.
 */
class AvroInstantPrecisionTest {
    private static final Instant WITH_NANOS = Instant.parse("2026-12-07T13:50:14.292514800Z");
    private static final Instant MILLIS_ONLY = Instant.parse("2026-12-07T13:50:14.292Z");

    @Test
    void avroDeclaresMillisecondPrecision() {
        assertThat(AvroFormat.TEMPORAL_PRECISION).isEqualTo(ChronoUnit.MILLIS);
    }

    @Test
    void theWireFormatStillDropsEverythingBelowOneMillisecond() throws Exception {
        var decoded = roundTrip(new TimestampedEvent("1", WITH_NANOS));

        assertThat(decoded.occurredAt()).isEqualTo(MILLIS_ONLY);
    }

    @Test
    void anInstantWithNanosecondsDoesNotEqualItsRoundTripSoTheComparisonMustTruncate() throws Exception {
        var expected = new TimestampedEvent("1", WITH_NANOS);
        var actual = roundTrip(expected);

        assertThat(actual).usingRecursiveComparison().isNotEqualTo(expected);
        assertThat(actual).usingRecursiveComparison()
                .withComparatorForType(TemporalComparators.instants(AvroFormat.TEMPORAL_PRECISION), Instant.class)
                .isEqualTo(expected);
    }

    @Test
    void theComparisonStillNoticesLossAtTheDeclaredPrecision() throws Exception {
        var expected = new TimestampedEvent("1", WITH_NANOS);
        var lostAMillisecond = new TimestampedEvent("1", roundTrip(expected).occurredAt().plusMillis(1));

        assertThatThrownBy(() -> assertThat(lostAMillisecond).usingRecursiveComparison()
                .withComparatorForType(TemporalComparators.instants(AvroFormat.TEMPORAL_PRECISION), Instant.class)
                .isEqualTo(expected))
                .isInstanceOf(AssertionError.class);
    }

    @Test
    void theMotherOnlyCreatesInstantsTheWireFormatCanCarry() {
        for (var attempt = 0; attempt < 100; attempt++) {
            var occurredAt = TimestampedEventMother.createTimestampedEvent().occurredAt();

            assertThat(occurredAt).isEqualTo(occurredAt.truncatedTo(AvroFormat.TEMPORAL_PRECISION));
        }
    }

    /**
     * The check above only fails on a machine whose clock is finer than a millisecond. The generated source does not
     * depend on the clock, so this one fails everywhere when the Mother does not truncate.
     */
    @Test
    void theGeneratedMotherTruncatesWhateverTheClockPrecision() throws IOException {
        var source = Files.readString(Path.of("target/prefab-test-sources/eventsonly/TimestampedEventMother.java"));

        assertThat(source).contains("Instant.now().truncatedTo(ChronoUnit.MILLIS)");
    }

    private static TimestampedEvent roundTrip(TimestampedEvent event) throws Exception {
        var format = AvroConformanceFixture.create(
                TimestampedEventToGenericRecordConverter.class,
                GenericRecordToTimestampedEventConverter.class,
                TimestampedEventReaderSchemaRegistrar.class);
        var wire = Wire.state();
        var encoded = format.encode(new SerializationFormat.EncodeContext("timestamps", event, wire));
        return (TimestampedEvent) format.decode(new SerializationFormat.DecodeContext("timestamps",
                encoded.payload(), encoded.metadata(), Optional.empty(),
                SerializationFormat.Target.of(TimestampedEvent.class), wire));
    }
}
