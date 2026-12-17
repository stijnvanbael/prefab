package be.appify.prefab.timings;

import be.appify.prefab.processor.PrefabProcessor;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Compiles a synthetic model with the annotation processor and records the timings the processor reports about itself
 * (TASK-496). The build compiles a few aggregates to keep the generator honest; the scheduled workflow raises
 * {@code prefab.timings.aggregates} to 200 and publishes the report.
 */
class SyntheticModelTimingsTest {
    private static final int AGGREGATES = Integer.getInteger("prefab.timings.aggregates", 8);

    @TempDir
    Path module;

    @Test
    void compilesTheSyntheticModelAndRecordsWhereTheProcessorSpendsItsTime() throws IOException {
        var sources = SyntheticModel.write(module.resolve("src/main/java"), AGGREGATES);
        var classes = Files.createDirectories(module.resolve("target/classes"));
        var generated = Files.createDirectories(module.resolve("target/generated-sources/annotations"));
        var compiler = ToolProvider.getSystemJavaCompiler();
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        var started = System.nanoTime();

        try (var fileManager = compiler.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8)) {
            fileManager.setLocationFromPaths(StandardLocation.CLASS_OUTPUT, List.of(classes));
            fileManager.setLocationFromPaths(StandardLocation.SOURCE_OUTPUT, List.of(generated));
            var options = List.of("-classpath", System.getProperty("java.class.path"), "-proc:full",
                    "-Aprefab.timings.enabled=true", "-Aprefab.frontend.thymeleaf.default=all");
            var task = compiler.getTask(null, fileManager, diagnostics, options, null,
                    fileManager.getJavaFileObjects(sources.toArray(Path[]::new)));
            task.setProcessors(List.of(new PrefabProcessor()));
            assertThat(task.call()).as(() -> "diagnostics: " + diagnostics.getDiagnostics()).isTrue();
        }
        var compilation = (System.nanoTime() - started) / 1_000_000;

        var report = diagnostics.getDiagnostics().stream()
                .filter(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.NOTE)
                .map(diagnostic -> diagnostic.getMessage(null))
                .filter(message -> message.startsWith("Prefab timings"))
                .findFirst().orElseThrow(() -> new AssertionError("The processor reported no timings"));
        assertThat(report).contains("aggregate writers", "frontends", "file output", "slowest aggregates");
        assertThat(generatedFiles(generated)).as("generated sources").isGreaterThan(AGGREGATES);
        publish(report, compilation, generatedFiles(generated));
    }

    private static long generatedFiles(Path directory) throws IOException {
        try (Stream<Path> files = Files.walk(directory)) {
            return files.filter(path -> path.toString().endsWith(".java")).count();
        }
    }

    /** Writes the report to the build directory, with the context that makes two reports comparable. */
    private static void publish(String report, long compilation, long generatedFiles) throws IOException {
        var directory = Path.of(System.getProperty("prefab.timings.directory", "target/processor-timings"));
        Files.createDirectories(directory);
        var text = """
                aggregates: %d
                generated sources: %d
                whole compilation (javac included): %d ms
                java: %s, %d processors
                %s
                """.formatted(AGGREGATES, generatedFiles, compilation, System.getProperty("java.version"),
                Runtime.getRuntime().availableProcessors(), report);
        Files.writeString(directory.resolve("report-%d.txt".formatted(AGGREGATES)), text);
        System.out.println(text);
    }
}
