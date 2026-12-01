package be.appify.prefab.avro.processor;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.processor.PrefabProcessor;
import com.google.testing.compile.JavaFileObjects;
import java.io.File;
import java.net.URISyntaxException;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

class AvroRuntimeModuleTest {

    @Test
    void reportsTheMissingRuntimeModuleWhenTheProcessorIsPresent() throws URISyntaxException {
        var avroRuntime = new File(AvroFormat.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                .toPath().toAbsolutePath().normalize();
        var classpath = Arrays.stream(System.getProperty("java.class.path").split(File.pathSeparator))
                .map(File::new)
                .filter(entry -> !entry.toPath().toAbsolutePath().normalize().equals(avroRuntime))
                .toList();
        var source = JavaFileObjects.forSourceString("example.Changed", """
                package example;
                import be.appify.prefab.core.annotations.Event;
                @Event(topic = "t", serialization = Event.Serialization.AVRO)
                public record Changed(String id) {}
                """);

        var compilation = javac()
                .withClasspath(classpath)
                .withProcessors(new PrefabProcessor())
                .compile(source);

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("Add prefab-avro");
    }
}
