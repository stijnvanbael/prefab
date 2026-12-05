package be.appify.prefab.processor;

import com.google.testing.compile.Compilation;
import com.google.testing.compile.JavaFileObjects;
import java.io.IOException;
import java.util.Properties;
import javax.tools.JavaFileObject;
import javax.tools.StandardLocation;
import org.junit.jupiter.api.Test;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static org.assertj.core.api.Assertions.assertThat;

class GeneratedCodeMarkerTest {

    @Test
    void recordsTheProcessorVersionOnceInTheClassOutput() throws IOException {
        var compilation = compile();

        assertThat(compilation).succeeded();
        var marker = new Properties();
        try (var input = compilation.generatedFile(StandardLocation.CLASS_OUTPUT, GeneratedCodeMarker.PATH)
                .orElseThrow()
                .openInputStream()) {
            marker.load(input);
        }
        assertThat(marker.getProperty("version"))
                .isEqualTo(processorVersion())
                .matches("\\d+\\.\\d+\\.\\d+.*");
    }

    private static String processorVersion() throws IOException {
        var properties = new Properties();
        try (var input = GeneratedCodeMarker.class.getResourceAsStream("version.properties")) {
            properties.load(input);
        }
        return properties.getProperty("version");
    }

    private static Compilation compile() {
        return javac().withProcessors(new PrefabProcessor()).compile(aggregate());
    }

    private static JavaFileObject aggregate() {
        return JavaFileObjects.forSourceString("test.marker.Gadget", """
                package test.marker;

                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.service.Reference;
                import org.springframework.data.annotation.Id;
                import org.springframework.data.annotation.Version;

                @Aggregate
                public record Gadget(@Id Reference<Gadget> id, @Version long version, String name) {
                    @Create
                    public Gadget(String name) {
                        this(Reference.create(), 0L, name);
                    }
                }
                """);
    }
}
