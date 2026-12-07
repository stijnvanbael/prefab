package be.appify.prefab.test.conformance;

import be.appify.prefab.core.api.GeneratedCodeSupport;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;

/**
 * Comparators for the recursive comparison of generated conformance tests. A serialization format declares the
 * precision with which it carries temporal values (see
 * {@link be.appify.prefab.core.format.SerializationFormat#temporalPrecision()}); these comparators truncate both sides
 * to exactly that unit and compare the result, so a value that lost more than the format promises still fails.
 */
@GeneratedCodeSupport
public final class TemporalComparators {
    private TemporalComparators() {
    }

    /**
     * Compares instants at the given precision.
     *
     * @param precision the precision the format guarantees
     * @return the comparator
     */
    public static Comparator<Instant> instants(ChronoUnit precision) {
        return Comparator.comparing(value -> value.truncatedTo(precision));
    }

    /**
     * Compares local date-times at the given precision.
     *
     * @param precision the precision the format guarantees
     * @return the comparator
     */
    public static Comparator<LocalDateTime> localDateTimes(ChronoUnit precision) {
        return Comparator.comparing(value -> value.truncatedTo(precision));
    }

    /**
     * Compares local times at the given precision.
     *
     * @param precision the precision the format guarantees
     * @return the comparator
     */
    public static Comparator<LocalTime> localTimes(ChronoUnit precision) {
        return Comparator.comparing(value -> value.truncatedTo(precision));
    }

    /**
     * Compares offset date-times at the given precision.
     *
     * @param precision the precision the format guarantees
     * @return the comparator
     */
    public static Comparator<OffsetDateTime> offsetDateTimes(ChronoUnit precision) {
        return Comparator.comparing(value -> value.truncatedTo(precision));
    }

    /**
     * Compares offset times at the given precision.
     *
     * @param precision the precision the format guarantees
     * @return the comparator
     */
    public static Comparator<OffsetTime> offsetTimes(ChronoUnit precision) {
        return Comparator.comparing(value -> value.truncatedTo(precision));
    }

    /**
     * Compares zoned date-times at the given precision.
     *
     * @param precision the precision the format guarantees
     * @return the comparator
     */
    public static Comparator<ZonedDateTime> zonedDateTimes(ChronoUnit precision) {
        return Comparator.comparing(value -> value.truncatedTo(precision));
    }
}
