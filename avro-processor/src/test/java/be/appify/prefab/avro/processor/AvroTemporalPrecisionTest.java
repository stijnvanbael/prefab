package be.appify.prefab.avro.processor;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.processor.PrefabProcessor;
import com.google.testing.compile.Compilation;
import com.google.testing.compile.JavaFileObjects;
import java.time.temporal.ChronoUnit;
import java.util.stream.Stream;
import javax.tools.JavaFileObject;
import org.junit.jupiter.api.Test;

import static be.appify.prefab.avro.processor.ProcessorTestUtil.generatedSourceOf;
import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Avro writes an {@code Instant} as {@code timestamp-millis}. The generated Mother must only create values that
 * survive that, and the generated conformance tests must compare at that precision, whatever the precision of the
 * clock of the machine that runs them.
 */
class AvroTemporalPrecisionTest {
    private static final JavaFileObject APPLICATION = JavaFileObjects.forSourceString("temporal.Application", """
            package temporal;
            @org.springframework.boot.SpringBootConfiguration
            public class Application {}
            """);
    private static final String TRUNCATED_INSTANT = "Instant.now().truncatedTo(ChronoUnit.MILLIS)";
    private static final String MILLIS_COMPARATOR = "TemporalComparators.instants(ChronoUnit.MILLIS)";

    private static final JavaFileObject INTEGRATION_TEST = JavaFileObjects.forSourceString(
            "be.appify.prefab.test.IntegrationTest", """
                    package be.appify.prefab.test;
                    import java.lang.annotation.ElementType;
                    import java.lang.annotation.Target;
                    @Target(ElementType.TYPE)
                    public @interface IntegrationTest {}
                    """);

    private static final JavaFileObject AVRO_EVENT = JavaFileObjects.forSourceString("temporal.AvroShipped", """
            package temporal;
            import be.appify.prefab.avro.format.AvroFormat;
            import be.appify.prefab.core.annotations.Event;
            import java.time.Instant;
            @Event(topic = "shipments", format = AvroFormat.class)
            public record AvroShipped(String id, Instant shippedAt) {}
            """);

    private static final JavaFileObject JSON_EVENT = JavaFileObjects.forSourceString("temporal.JsonShipped", """
            package temporal;
            import be.appify.prefab.core.annotations.Event;
            import java.time.Instant;
            @Event(topic = "json-shipments")
            public record JsonShipped(String id, Instant shippedAt) {}
            """);

    @Test
    void pluginDeclaresTheSamePrecisionAsTheRuntimeFormat() {
        var runtimeFormat = new AvroFormat(null, (be.appify.prefab.core.messaging.EventRegistry) null);

        assertThat(new AvroPlugin().temporalPrecision())
                .isEqualTo(runtimeFormat.temporalPrecision())
                .isEqualTo(ChronoUnit.MILLIS);
    }

    @Test
    void motherTruncatesInstantsOfAnAvroEventToMillis() {
        var compilation = compile(AVRO_EVENT);

        assertThat(compilation).succeeded();
        assertThat(generatedSourceOf(compilation, "temporal.AvroShippedMother"))
                .contains(TRUNCATED_INSTANT)
                .contains("import java.time.temporal.ChronoUnit;");
    }

    @Test
    void motherKeepsFullPrecisionWhenEveryFormatInTheModuleIsLossless() {
        var compilation = compile(JSON_EVENT);

        assertThat(compilation).succeeded();
        assertThat(generatedSourceOf(compilation, "temporal.JsonShippedMother"))
                .contains("Instant.now()")
                .doesNotContain("truncatedTo");
    }

    @Test
    void motherTruncatesForEveryEventOfAModuleThatAlsoUsesAvro() {
        var compilation = compile(AVRO_EVENT, JSON_EVENT);

        assertThat(compilation).succeeded();
        assertThat(generatedSourceOf(compilation, "temporal.AvroShippedMother")).contains(TRUNCATED_INSTANT);
        assertThat(generatedSourceOf(compilation, "temporal.JsonShippedMother")).contains(TRUNCATED_INSTANT);
    }

    @Test
    void motherTruncatesInstantsInListsAndNestedRecordsToo() {
        var compilation = compile(
                JavaFileObjects.forSourceString("temporal.Journey", """
                        package temporal;
                        import be.appify.prefab.avro.format.AvroFormat;
                        import be.appify.prefab.core.annotations.Event;
                        import java.time.Instant;
                        import java.util.List;
                        @Event(topic = "journeys", format = AvroFormat.class)
                        public record Journey(String id, List<Instant> stops, Leg first) {}
                        """),
                JavaFileObjects.forSourceString("temporal.Leg", """
                        package temporal;
                        import java.time.Instant;
                        public record Leg(String name, Instant departedAt) {}
                        """));

        assertThat(compilation).succeeded();
        assertThat(generatedSourceOf(compilation, "temporal.JourneyMother"))
                .contains("List.of(Instant.now().truncatedTo(ChronoUnit.MILLIS))");
        assertThat(generatedSourceOf(compilation, "temporal.LegMother")).contains(TRUNCATED_INSTANT);
    }

    @Test
    void applicationAndStandaloneAvroChecksCompareInstantsAtMillisPrecision() {
        var application = compile(APPLICATION, AVRO_EVENT);
        var standalone = compile(AVRO_EVENT);

        assertThat(application).succeeded();
        assertThat(standalone).succeeded();
        assertThat(generatedSourceOf(application, "temporal.AvroShippedEventConformanceTest"))
                .contains(MILLIS_COMPARATOR)
                .contains("withComparatorForType(BigDecimal::compareTo, BigDecimal.class)");
        assertThat(generatedSourceOf(standalone, "temporal.AvroShippedEventFormatConformanceTest"))
                .contains(MILLIS_COMPARATOR)
                .contains("withComparatorForType(BigDecimal::compareTo, BigDecimal.class)");
    }

    @Test
    void conformanceTestOfAnAvroEventComparesTheOtherTemporalTypesAtMillisPrecisionToo() {
        var compilation = compile(AVRO_EVENT);

        assertThat(generatedSourceOf(compilation, "temporal.AvroShippedEventFormatConformanceTest"))
                .contains("TemporalComparators.localDateTimes(ChronoUnit.MILLIS), LocalDateTime.class")
                .contains("TemporalComparators.localTimes(ChronoUnit.MILLIS), LocalTime.class")
                .contains("TemporalComparators.offsetDateTimes(ChronoUnit.MILLIS), OffsetDateTime.class")
                .contains("TemporalComparators.offsetTimes(ChronoUnit.MILLIS), OffsetTime.class")
                .contains("TemporalComparators.zonedDateTimes(ChronoUnit.MILLIS), ZonedDateTime.class");
    }

    @Test
    void conformanceTestOfALosslessEventComparesTemporalValuesExactly() {
        var application = compile(APPLICATION, JSON_EVENT);
        var standalone = compile(JSON_EVENT);

        assertThat(application).succeeded();
        assertThat(standalone).succeeded();
        assertThat(generatedSourceOf(application, "temporal.JsonShippedEventConformanceTest"))
                .doesNotContain("TemporalComparators");
        assertThat(generatedSourceOf(standalone, "temporal.JsonShippedEventFormatConformanceTest"))
                .doesNotContain("TemporalComparators");
    }

    @Test
    void conformanceTestOfALosslessEventStaysExactNextToAnAvroEvent() {
        var compilation = compile(AVRO_EVENT, JSON_EVENT);

        assertThat(generatedSourceOf(compilation, "temporal.JsonShippedEventFormatConformanceTest"))
                .doesNotContain("TemporalComparators");
        assertThat(generatedSourceOf(compilation, "temporal.AvroShippedEventFormatConformanceTest"))
                .contains(MILLIS_COMPARATOR);
    }

    private static Compilation compile(JavaFileObject... events) {
        var sources = Stream.concat(Stream.of(INTEGRATION_TEST), Stream.of(events)).toList();
        return javac().withProcessors(new PrefabProcessor()).compile(sources);
    }
}
