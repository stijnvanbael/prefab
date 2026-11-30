package be.appify.prefab.avro.processor;

import be.appify.prefab.processor.PrefabProcessor;
import com.google.testing.compile.JavaFileObjects;
import org.junit.jupiter.api.Test;

import static be.appify.prefab.avro.processor.ProcessorTestUtil.generatedSourceOf;
import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static org.assertj.core.api.Assertions.assertThat;

class AvroFormatSelectionTest {

    private static final String EVENT = """
            package event.format;
            import be.appify.prefab.avro.format.AvroFormat;
            import be.appify.prefab.core.annotations.Event;
            @Event(topic = "orders", format = AvroFormat.class)
            public record OrderPlaced(String id) {}
            """;

    @Test
    void formatAttributeGeneratesTheAvroArtefactsAndRegistersTheFormatClass() {
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("event.format.OrderPlaced", EVENT));

        assertThat(compilation).succeeded();
        assertThat(generatedSourceOf(compilation, "event.format.infrastructure.avro.OrderPlacedSchemaFactory"))
                .contains("OrderPlaced");
        assertThat(generatedSourceOf(compilation, "event.format.infrastructure.event.OrderPlacedEventTypeRegistrar"))
                .contains("AvroFormat.class");
    }

    @Test
    void compilerOptionMakesAvroTheDefaultOfTheModule() {
        var compilation = javac().withProcessors(new PrefabProcessor())
                .withOptions("-Aprefab.events.format=be.appify.prefab.avro.format.AvroFormat")
                .compile(JavaFileObjects.forSourceString("event.format.OrderPlaced", """
                        package event.format;
                        import be.appify.prefab.core.annotations.Event;
                        @Event(topic = "orders")
                        public record OrderPlaced(String id) {}
                        """));

        assertThat(compilation).succeeded();
        assertThat(generatedSourceOf(compilation, "event.format.infrastructure.avro.OrderPlacedSchemaFactory"))
                .contains("OrderPlaced");
    }

    @Test
    void legacySerializationStillSelectsAvro() {
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("event.format.OrderPlaced", """
                        package event.format;
                        import be.appify.prefab.core.annotations.Event;
                        @Event(topic = "orders", serialization = Event.Serialization.AVRO)
                        public record OrderPlaced(String id) {}
                        """));

        assertThat(compilation).succeeded();
        assertThat(generatedSourceOf(compilation, "event.format.infrastructure.event.OrderPlacedEventTypeRegistrar"))
                .contains("AvroFormat.class");
    }
}
