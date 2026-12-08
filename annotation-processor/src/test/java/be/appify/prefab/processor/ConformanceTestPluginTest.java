package be.appify.prefab.processor;

import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.processor.format.ConformanceTestFormat;
import be.appify.prefab.processor.format.SerializationFormatPlugin;
import com.google.testing.compile.JavaFileObjects;
import com.palantir.javapoet.CodeBlock;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.ServiceLoader;
import javax.tools.StandardLocation;
import org.junit.jupiter.api.Test;

import static be.appify.prefab.processor.test.ProcessorTestUtil.sourceOf;
import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

class ConformanceTestPluginTest {

    @Test
    void withoutRestKeepsEventTestsButDoesNotCheckControllersOrGenerateSecurityTests() {
        var compilation = javac()
                .withProcessors(FrontendTestProcessors.withoutRest())
                .compile(
                        JavaFileObjects.forSourceString("be.appify.prefab.test.IntegrationTest", """
                                package be.appify.prefab.test;
                                import java.lang.annotation.ElementType;
                                import java.lang.annotation.Target;
                                @Target(ElementType.TYPE)
                                public @interface IntegrationTest {}
                                """),
                        sourceOf("handwritten/source/Order.java"),
                        sourceOf("handwritten/source/ClashingOrderController.java"),
                        JavaFileObjects.forSourceString("test.conformance.OrderEvent", """
                                package test.conformance;
                                import be.appify.prefab.core.annotations.Event;
                                @Event(topic = "orders")
                                public record OrderEvent(String value) {}
                                """));

        assertThat(compilation).succeeded();
        assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/conformance/OrderEventEventConformanceTest.java");
        org.junit.jupiter.api.Assertions.assertTrue(compilation.generatedFiles().stream()
                .noneMatch(file -> file.getName().contains("OrderSecurityConformanceTest")));
    }

    @Test
    void moduleCanDisableEventConformanceTests() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .withOptions("-Aprefab.plugin.conformancetest.enabled=false")
                .compile(
                        JavaFileObjects.forSourceString("be.appify.prefab.test.IntegrationTest", """
                                package be.appify.prefab.test;
                                import java.lang.annotation.ElementType;
                                import java.lang.annotation.Target;
                                @Target(ElementType.TYPE)
                                public @interface IntegrationTest {}
                                """),
                        JavaFileObjects.forSourceString("test.conformance.OrderEvent", """
                                package test.conformance;
                                import be.appify.prefab.core.annotations.Event;
                                @Event(topic = "orders")
                                public record OrderEvent(String value) {}
                                """));

        assertThat(compilation).succeeded();
        org.junit.jupiter.api.Assertions.assertTrue(compilation.generatedFiles().stream()
                .noneMatch(file -> file.getName().contains("OrderEventEventConformanceTest")));
        org.junit.jupiter.api.Assertions.assertTrue(compilation.generatedFiles().stream()
                .noneMatch(file -> file.getName().contains("OrderEventEventFormatConformanceTest")));
    }

    @Test
    void unsupportedStandaloneFormatsAreExplicitlyDisabled() {
        for (var requiresMetadata : List.of(false, true)) {
            var plugins = new ArrayList<PrefabPlugin>();
            ServiceLoader.load(PrefabPlugin.class).forEach(plugins::add);
            plugins.add(new UnsupportedConformanceFormatPlugin(requiresMetadata));
            var compilation = javac()
                    .withProcessors(new PrefabProcessor(plugins))
                    .withOptions("-Aprefab.events.format=" + ConformanceTestFormat.class.getName())
                    .compile(
                            JavaFileObjects.forSourceString("be.appify.prefab.test.IntegrationTest", """
                                    package be.appify.prefab.test;
                                    public @interface IntegrationTest {}
                                    """),
                            JavaFileObjects.forSourceString("test.conformance.UnsupportedEvent", """
                                    package test.conformance;
                                    import be.appify.prefab.core.annotations.Event;
                                    @Event(topic = "events")
                                    public record UnsupportedEvent(String value) {}
                                    """));

            assertThat(compilation).succeeded();
            assertThat(compilation)
                    .generatedFile(StandardLocation.CLASS_OUTPUT,
                            "test/conformance/UnsupportedEventEventFormatConformanceTest.java")
                    .contentsAsUtf8String()
                    .contains("No standalone conformance fixture for " + ConformanceTestFormat.class.getName());
            assertThat(compilation)
                    .generatedFile(StandardLocation.CLASS_OUTPUT,
                            "test/conformance/UnsupportedEventEventFormatConformanceTest.java")
                    .contentsAsUtf8String()
                    .contains("@Disabled");
        }
    }

    @Test
    void aFormatThatDeclaresMillisecondPrecisionTruncatesTheMotherAndTheComparison() {
        var plugins = new ArrayList<PrefabPlugin>();
        ServiceLoader.load(PrefabPlugin.class).forEach(plugins::add);
        plugins.add(new MillisecondFormatPlugin());
        var compilation = javac()
                .withProcessors(new PrefabProcessor(plugins))
                .withOptions("-Aprefab.events.format=" + ConformanceTestFormat.class.getName())
                .compile(
                        JavaFileObjects.forSourceString("be.appify.prefab.test.IntegrationTest", """
                                package be.appify.prefab.test;
                                public @interface IntegrationTest {}
                                """),
                        JavaFileObjects.forSourceString("test.conformance.Stamped", """
                                package test.conformance;
                                import be.appify.prefab.core.annotations.Event;
                                import java.time.Instant;
                                @Event(topic = "stamped")
                                public record Stamped(Instant at) {}
                                """));

        assertThat(compilation).succeeded();
        assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/conformance/StampedMother.java")
                .contentsAsUtf8String()
                .contains("Instant.now().truncatedTo(ChronoUnit.MILLIS)");
        assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/conformance/StampedEventFormatConformanceTest.java")
                .contentsAsUtf8String()
                .contains("TemporalComparators.instants(ChronoUnit.MILLIS), Instant.class");
    }

    @Test
    void aFormatWithoutADeclaredPrecisionIsLossless() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(
                        JavaFileObjects.forSourceString("be.appify.prefab.test.IntegrationTest", """
                                package be.appify.prefab.test;
                                public @interface IntegrationTest {}
                                """),
                        JavaFileObjects.forSourceString("test.conformance.Stamped", """
                                package test.conformance;
                                import be.appify.prefab.core.annotations.Event;
                                import java.time.Instant;
                                @Event(topic = "stamped")
                                public record Stamped(Instant at) {}
                                """));

        assertThat(compilation).succeeded();
        assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/conformance/StampedMother.java")
                .contentsAsUtf8String()
                .doesNotContain("truncatedTo");
        assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/conformance/StampedEventFormatConformanceTest.java")
                .contentsAsUtf8String()
                .doesNotContain("TemporalComparators");
    }

    private record MillisecondFormatPlugin() implements SerializationFormatPlugin {
        @Override
        public Class<? extends SerializationFormat> formatType() {
            return ConformanceTestFormat.class;
        }

        @Override
        public ChronoUnit temporalPrecision() {
            return ChronoUnit.MILLIS;
        }

        @Override
        public Optional<ConformanceFixture> conformanceFixture(TypeManifest payload) {
            return Optional.of(new ConformanceFixture(CodeBlock.of("new $T()", ConformanceTestFormat.class), false));
        }
    }

    private record UnsupportedConformanceFormatPlugin(boolean requiresMetadata) implements SerializationFormatPlugin {
        @Override
        public Class<? extends SerializationFormat> formatType() {
            return ConformanceTestFormat.class;
        }

        @Override
        public Optional<ConformanceFixture> conformanceFixture(TypeManifest payload) {
            return requiresMetadata
                    ? Optional.of(new ConformanceFixture(CodeBlock.of("new $T()", ConformanceTestFormat.class), false))
                    : Optional.empty();
        }
    }

    @Test
    void genericEventTestsUseTheConcreteMotherFactory() throws Exception {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(
                        JavaFileObjects.forSourceString("be.appify.prefab.test.IntegrationTest", """
                                package be.appify.prefab.test;
                                import java.lang.annotation.ElementType;
                                import java.lang.annotation.Target;
                                @Target(ElementType.TYPE)
                                public @interface IntegrationTest {}
                                """),
                        JavaFileObjects.forSourceString("test.conformance.GenericEvent", """
                                package test.conformance;
                                import be.appify.prefab.core.annotations.Event;
                                @Event(topic = "strings", typeArguments = String.class)
                                public record GenericEvent<T>(T value) {}
                                """));

        assertThat(compilation).succeeded();
        var generatedTest = compilation.generatedFiles().stream()
                .filter(file -> file.getName().endsWith("EventConformanceTest.java"))
                .findFirst().orElseThrow();
        org.assertj.core.api.Assertions.assertThat(generatedTest.getCharContent(false).toString())
                .contains("Mother.createGenericEvent_");
    }

    @Test
    void generatesSecurityAndEventRoundTripTests() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(
                        JavaFileObjects.forSourceString("be.appify.prefab.test.IntegrationTest", """
                                package be.appify.prefab.test;

                                import java.lang.annotation.ElementType;
                                import java.lang.annotation.Target;

                                @Target(ElementType.TYPE)
                                public @interface IntegrationTest {
                                }
                                """),
                        JavaFileObjects.forSourceString("test.conformance.Invoice", """
                                package test.conformance;

                                import be.appify.prefab.core.annotations.Aggregate;
                                import be.appify.prefab.core.annotations.operation.Create;
                                import be.appify.prefab.core.annotations.operation.GetById;
                                import be.appify.prefab.core.service.Reference;
                                import org.springframework.data.annotation.Id;
                                import org.springframework.data.annotation.Version;

                                @Aggregate
                                @GetById
                                public record Invoice(
                                        @Id Reference<Invoice> id,
                                        @Version long version,
                                        String number
                                ) {
                                    @Create
                                    public Invoice(String number) {
                                        this(Reference.create(), 0L, number);
                                    }
                                }
                                """),
                        JavaFileObjects.forSourceString("test.conformance.InvoiceEvent", """
                                package test.conformance;

                                import be.appify.prefab.core.annotations.Event;

                                @Event(topic = "invoice-events")
                                public sealed interface InvoiceEvent permits InvoiceEvent.Created {
                                    record Created(String number) implements InvoiceEvent {
                                    }
                                }
                                """));

        assertThat(compilation).succeeded();
        assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/conformance/InvoiceSecurityConformanceTest.java")
                .contentsAsUtf8String()
                .contains("Anonymous request to secured endpoint");
        assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/conformance/InvoiceSecurityConformanceTest.java")
                .contentsAsUtf8String()
                .contains("assertEndpointSecurity(\"POST\", \"/invoices\", false, \"\", \"\")");
        assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/conformance/InvoiceSecurityConformanceTest.java")
                .contentsAsUtf8String()
                .contains("@IntegrationTest\n");
        assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/conformance/InvoiceSecurityConformanceTest.java")
                .contentsAsUtf8String()
                .doesNotContain("prefab.test.containers");

        assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/conformance/InvoiceEventEventConformanceTest.java")
                .contentsAsUtf8String()
                .contains("InvoiceEventCreatedMother.createInvoiceEventCreated()");
        assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/conformance/InvoiceEventEventConformanceTest.java")
                .contentsAsUtf8String()
                .contains("codec.encode(\"invoice-events\", expected).decode()");
        assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/conformance/InvoiceEventEventConformanceTest.java")
                .contentsAsUtf8String()
                .contains("@IntegrationTest\n");
        assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/conformance/InvoiceEventEventConformanceTest.java")
                .contentsAsUtf8String()
                .doesNotContain("prefab.test.containers");
        assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/conformance/InvoiceEventEventConformanceTest.java")
                .contentsAsUtf8String()
                .contains("Event InvoiceEvent should round-trip through the platform serializer");
        assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/conformance/InvoiceEventEventConformanceTest.java")
                .contentsAsUtf8String()
                .contains("EventConformanceConditions#hasApplication");
        assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/conformance/InvoiceEventEventConformanceTest.java")
                .contentsAsUtf8String()
                .contains("No platform MessageCodec registered for event InvoiceEvent");
        assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/conformance/InvoiceEventEventFormatConformanceTest.java")
                .contentsAsUtf8String()
                .contains("EventConformanceConditions#hasNoApplication");
        assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/conformance/InvoiceEventEventFormatConformanceTest.java")
                .contentsAsUtf8String()
                .contains("new JsonFormat()");
        assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/conformance/InvoiceEventEventFormatConformanceTest.java")
                .contentsAsUtf8String()
                .contains("Target.of(InvoiceEvent.class)");
        assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/conformance/InvoiceEventEventFormatConformanceTest.java")
                .contentsAsUtf8String()
                .doesNotContain("@IntegrationTest");
    }

    @Test
    void aggregateAndEventCanOptOutOfTheirConformanceTests() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(
                        JavaFileObjects.forSourceString("be.appify.prefab.test.IntegrationTest", """
                                package be.appify.prefab.test;

                                import java.lang.annotation.ElementType;
                                import java.lang.annotation.Target;

                                @Target(ElementType.TYPE)
                                public @interface IntegrationTest {
                                }
                                """),
                        JavaFileObjects.forSourceString("test.optout.DisabledAggregate", """
                                package test.optout;

                                import be.appify.prefab.core.annotations.Aggregate;
                                import be.appify.prefab.core.annotations.operation.Create;
                                import be.appify.prefab.core.service.Reference;
                                import org.springframework.data.annotation.Id;
                                import org.springframework.data.annotation.Version;

                                @Aggregate(conformanceTest = false)
                                public record DisabledAggregate(
                                        @Id Reference<DisabledAggregate> id,
                                        @Version long version,
                                        String name
                                ) {
                                    @Create
                                    public DisabledAggregate(String name) {
                                        this(Reference.create(), 0L, name);
                                    }
                                }
                                """),
                        JavaFileObjects.forSourceString("test.optout.DisabledEvent", """
                                package test.optout;

                                import be.appify.prefab.core.annotations.Event;

                                @Event(topic = "disabled-events", conformanceTest = false)
                                public record DisabledEvent(String name) {
                                }
                                """));

        assertThat(compilation).succeeded();
        org.junit.jupiter.api.Assertions.assertTrue(compilation.generatedFiles().stream()
                .noneMatch(file -> file.getName().contains("DisabledAggregateSecurityConformanceTest")));
        org.junit.jupiter.api.Assertions.assertTrue(compilation.generatedFiles().stream()
                .noneMatch(file -> file.getName().contains("DisabledEventEventConformanceTest")));
        org.junit.jupiter.api.Assertions.assertTrue(compilation.generatedFiles().stream()
                .noneMatch(file -> file.getName().contains("DisabledEventEventFormatConformanceTest")));
    }
}
