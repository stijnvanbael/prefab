package be.appify.prefab.test.conformance;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TemporalComparatorsTest {
    private static final Instant WITH_NANOS = Instant.parse("2026-12-07T13:50:14.292514800Z");
    private static final Instant TRUNCATED_TO_MILLIS = Instant.parse("2026-12-07T13:50:14.292Z");

    @Test
    void instantsThatDifferBelowThePrecisionAreEqual() {
        assertThat(TemporalComparators.instants(ChronoUnit.MILLIS).compare(WITH_NANOS, TRUNCATED_TO_MILLIS)).isZero();
    }

    @Test
    void instantsThatDifferAtThePrecisionAreNotEqual() {
        assertThat(TemporalComparators.instants(ChronoUnit.MILLIS)
                .compare(WITH_NANOS, TRUNCATED_TO_MILLIS.plusMillis(1))).isNotZero();
    }

    @Test
    void theComparisonIsNotLooserThanThePrecision() {
        assertThat(TemporalComparators.instants(ChronoUnit.MILLIS)
                .compare(WITH_NANOS, WITH_NANOS.plusMillis(1))).isNotZero();
        assertThat(TemporalComparators.instants(ChronoUnit.SECONDS)
                .compare(WITH_NANOS, WITH_NANOS.plusMillis(1))).isZero();
    }

    @Test
    void aLosslessPrecisionComparesExactly() {
        assertThat(TemporalComparators.instants(ChronoUnit.NANOS).compare(WITH_NANOS, TRUNCATED_TO_MILLIS))
                .isNotZero();
    }

    @Test
    void otherTemporalTypesAreComparedAtThePrecisionToo() {
        var millis = ChronoUnit.MILLIS;
        var offset = ZoneOffset.ofHours(2);
        var dateTime = LocalDateTime.ofInstant(WITH_NANOS, ZoneOffset.UTC);
        var time = dateTime.toLocalTime();

        assertThat(TemporalComparators.localDateTimes(millis).compare(dateTime, dateTime.truncatedTo(millis))).isZero();
        assertThat(TemporalComparators.localTimes(millis).compare(time, time.truncatedTo(millis))).isZero();
        assertThat(TemporalComparators.offsetDateTimes(millis)
                .compare(OffsetDateTime.ofInstant(WITH_NANOS, offset),
                        OffsetDateTime.ofInstant(TRUNCATED_TO_MILLIS, offset))).isZero();
        assertThat(TemporalComparators.offsetTimes(millis)
                .compare(OffsetTime.ofInstant(WITH_NANOS, offset),
                        OffsetTime.ofInstant(TRUNCATED_TO_MILLIS, offset))).isZero();
        assertThat(TemporalComparators.zonedDateTimes(millis)
                .compare(ZonedDateTime.ofInstant(WITH_NANOS, offset),
                        ZonedDateTime.ofInstant(TRUNCATED_TO_MILLIS, offset))).isZero();
        assertThat(TemporalComparators.localTimes(millis).compare(time, LocalTime.of(0, 0))).isNotZero();
    }
}
