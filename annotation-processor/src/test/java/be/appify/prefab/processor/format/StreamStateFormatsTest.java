package be.appify.prefab.processor.format;

import be.appify.prefab.processor.PrefabProcessor;
import com.google.testing.compile.JavaFileObjects;
import org.junit.jupiter.api.Test;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

class StreamStateFormatsTest {

    private static com.google.testing.compile.Compilation compile(String annotation) {
        return javac().withProcessors(new PrefabProcessor()).compile(JavaFileObjects.forSourceString("example.Totals", """
                package example;

                import be.appify.prefab.core.annotations.StreamState;
                import be.appify.prefab.core.format.JsonFormat;
                import be.appify.prefab.processor.format.StateTestFormats.HeaderBoundFormat;
                import be.appify.prefab.processor.format.StateTestFormats.SelfContainedFormat;
                import be.appify.prefab.avro.format.AvroFormat;

                %s
                public record Totals(String id, long total) {
                }
                """.formatted(annotation)));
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
        var compilation = compile("@StreamState(format = AvroFormat.class)");

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("prefab-avro-processor");
    }
}
