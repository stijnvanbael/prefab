package be.appify.prefab.processor.format;

import be.appify.prefab.processor.PrefabProcessor;
import com.google.testing.compile.JavaFileObjects;
import java.io.IOException;
import org.junit.jupiter.api.Test;

import static com.google.common.truth.Truth.assertThat;
import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

class EventFormatsTest {

    private static String registrarOf(com.google.testing.compile.Compilation compilation) throws IOException {
        var registrar = compilation.generatedSourceFiles().stream()
                .filter(file -> file.getName().endsWith("EventTypeRegistrar.java"))
                .findFirst().orElseThrow();
        return registrar.getCharContent(false).toString();
    }

    @Test
    void defaultsToJsonFormat() throws IOException {
        var compilation = javac().withProcessors(new PrefabProcessor()).compile(source("@Event(topic = \"t\")"));

        assertThat(compilation).succeeded();
        assertThat(registrarOf(compilation)).contains("JsonFormat.class");
    }

    @Test
    void explicitJsonFormat() throws IOException {
        var compilation = javac().withProcessors(new PrefabProcessor()).compile(
                source("@Event(topic = \"t\", format = JsonFormat.class)", "import be.appify.prefab.core.format.JsonFormat;"));

        assertThat(compilation).succeeded();
        assertThat(registrarOf(compilation)).contains("JsonFormat.class");
    }

    @Test
    void compilerOptionSetsTheDefaultFormat() {
        var compilation = javac().withProcessors(new PrefabProcessor())
                .withOptions("-Aprefab.events.format=example.CustomFormat")
                .compile(source("@Event(topic = \"t\")"));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("No SerializationFormatPlugin for example.CustomFormat");
    }

    @Test
    void explicitSerializationBeatsTheCompilerOption() throws IOException {
        var compilation = javac().withProcessors(new PrefabProcessor())
                .withOptions("-Aprefab.events.format=example.CustomFormat")
                .compile(source("@Event(topic = \"t\", serialization = Event.Serialization.JSON)"));

        assertThat(compilation).succeeded();
        assertThat(registrarOf(compilation)).contains("JsonFormat.class");
    }

    @Test
    void rejectsFormatAndSerializationTogether() {
        var compilation = javac().withProcessors(new PrefabProcessor()).compile(source(
                "@Event(topic = \"t\", format = JsonFormat.class, serialization = Event.Serialization.JSON)",
                "import be.appify.prefab.core.format.JsonFormat;"));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("sets both format and serialization");
    }

    @Test
    void rejectsAvroFormatWithoutAvroProcessorOnThePath() {
        var avroFormat = JavaFileObjects.forSourceString("be.appify.prefab.avro.format.AvroFormat", """
                package be.appify.prefab.avro.format;
                public abstract class AvroFormat implements be.appify.prefab.core.format.SerializationFormat {}
                """);
        var compilation = javac().withProcessors(new PrefabProcessor()).compile(
                source("@Event(topic = \"t\", format = AvroFormat.class)",
                        "import be.appify.prefab.avro.format.AvroFormat;"),
                avroFormat);

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("prefab-avro-processor");
    }

    @Test
    void reportsMissingAvroRuntimeEvenWithoutItsProcessor() {
        var compilation = javac().withProcessors(new PrefabProcessor()).compile(source(
                "@Event(topic = \"t\", format = AvroFormat.class)",
                "import be.appify.prefab.avro.format.AvroFormat;"));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("Add prefab-avro");
    }

    @Test
    void rejectsLegacyAvroSerializationWithoutAvroProcessorOnThePath() {
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(source("@Event(topic = \"t\", serialization = Event.Serialization.AVRO)"));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("prefab-avro-processor");
    }

    private static javax.tools.JavaFileObject source(String annotation, String... imports) {
        return JavaFileObjects.forSourceString("example.Changed", """
                package example;
                import be.appify.prefab.core.annotations.Event;
                %s
                %s
                public record Changed(String id) {}
                """.formatted(String.join("\n", imports), annotation));
    }
}
