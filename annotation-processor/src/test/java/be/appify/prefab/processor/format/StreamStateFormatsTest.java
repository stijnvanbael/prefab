package be.appify.prefab.processor.format;

import be.appify.prefab.processor.PrefabProcessor;
import com.google.testing.compile.Compilation;
import com.google.testing.compile.JavaFileObjects;
import java.util.ArrayList;
import java.util.List;
import javax.tools.JavaFileObject;
import org.junit.jupiter.api.Test;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

class StreamStateFormatsTest {

    private static Compilation compile(String annotation, JavaFileObject... dependencies) {
        var sources = new ArrayList<>(List.of(dependencies));
        sources.add(JavaFileObjects.forSourceString("example.Totals", """
                package example;

                import be.appify.prefab.core.annotations.StreamState;
                import be.appify.prefab.core.format.JsonFormat;
                import be.appify.prefab.processor.format.StateTestFormats.HeaderBoundFormat;
                import be.appify.prefab.processor.format.StateTestFormats.SelfContainedFormat;

                %s
                public record Totals(String id, long total) {
                }
                """.formatted(annotation)));
        return javac().withProcessors(new PrefabProcessor()).compile(sources);
    }

    @Test
    void acceptsAFormatThatDecodesWithoutMetadata() {
        assertThat(compile("@StreamState(format = SelfContainedFormat.class)")).succeeded();
    }

    @Test
    void acceptsJsonAndTheDefault() {
        assertThat(compile("@StreamState")).succeeded();
        assertThat(compile("@StreamState(format = JsonFormat.class)")).succeeded();
    }

    @Test
    void rejectsAFormatThatRequiresMetadata() {
        var compilation = compile("@StreamState(format = HeaderBoundFormat.class)");

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("needs transport metadata");
    }

    @Test
    void rejectsAFormatWithoutPluginAndNamesTheModule() {
        var avroFormat = JavaFileObjects.forSourceString("be.appify.prefab.avro.format.AvroFormat", """
                package be.appify.prefab.avro.format;
                public abstract class AvroFormat implements be.appify.prefab.core.format.SerializationFormat {}
                """);
        var compilation = compile("@StreamState(format = be.appify.prefab.avro.format.AvroFormat.class)", avroFormat);

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("prefab-avro-processor");
    }
}
