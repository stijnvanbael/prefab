package be.appify.prefab.avro.processor;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.processor.PrefabProcessor;
import com.google.testing.compile.JavaFileObjects;
import java.io.File;
import java.net.URISyntaxException;
import java.util.Arrays;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

class AvroRuntimeModuleTest {

    @Test
    void reportsTheMissingRuntimeModuleWhenTheProcessorIsPresent() throws URISyntaxException {
        assertMissingRuntimeModule("@Event(topic = \"t\", format = AvroFormat.class)",
                "import be.appify.prefab.avro.format.AvroFormat;");
    }

    @Test
    void reportsTheMissingRuntimeModuleForTheCompilerOption() throws URISyntaxException {
        assertMissingRuntimeModule("@Event(topic = \"t\")", "",
                "-Aprefab.events.format=be.appify.prefab.avro.format.AvroFormat");
    }

    @ParameterizedTest
    @MethodSource("explicitFormats")
    void reportsTheMissingRuntimeModuleForExplicitFormat(String annotation, String imports) throws URISyntaxException {
        assertMissingRuntimeModule(annotation, imports);
    }

    private static Stream<Arguments> explicitFormats() {
        return Stream.of(
                Arguments.of("@Event(topic = \"t\", format = AvroFormat.class)",
                        "import be.appify.prefab.avro.format.AvroFormat;"),
                Arguments.of("@Event(topic = \"t\", format = AvroFormat.class)",
                        "import be.appify.prefab.avro.format.*;"),
                Arguments.of("@Event(topic = \"t\", format = be.appify.prefab.avro.format.AvroFormat.class)", ""),
                Arguments.of("@Event(topic = \"a\") @Event(topic = \"b\", format = AvroFormat.class)",
                        "import be.appify.prefab.avro.format.AvroFormat;"));
    }

    private void assertMissingRuntimeModule(String annotation, String imports, String... options) throws URISyntaxException {
        var avroRuntime = new File(AvroFormat.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                .toPath().toAbsolutePath().normalize();
        var classpath = Arrays.stream(System.getProperty("java.class.path").split(File.pathSeparator))
                .map(File::new)
                .filter(entry -> !entry.toPath().toAbsolutePath().normalize().equals(avroRuntime))
                .toList();
        var source = JavaFileObjects.forSourceString("example.Changed", """
                package example;
                import be.appify.prefab.core.annotations.Event;
                %s
                %s
                public record Changed(String id) {}
                """.formatted(imports, annotation));

        var compilation = javac()
                .withClasspath(classpath)
                .withOptions(Arrays.asList(options))
                .withProcessors(new PrefabProcessor())
                .compile(source);

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("Avro events require the prefab-avro runtime module");
    }
}
