package be.appify.prefab.processor;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class ProcessorTimingsTest {
    private static final long MILLISECOND = 1_000_000L;

    @TempDir
    Path module;

    @Test
    void offTimingsRunTheActionAndReportNothing() {
        var timings = ProcessorTimings.of(Map.of());

        var result = timings.phase("validation", () -> "result");

        assertThat(result).isEqualTo("result");
        assertThat(timings).isSameAs(ProcessorTimings.OFF);
        assertThat(timings.report()).isEmpty();
    }

    @Test
    void optionTurnsRecordingOn() {
        assertThat(ProcessorTimings.of(Map.of(ProcessorTimings.OPTION, "true")))
                .isInstanceOf(ProcessorTimings.Recording.class);
        assertThat(ProcessorTimings.of(Map.of(ProcessorTimings.OPTION, "false"))).isSameAs(ProcessorTimings.OFF);
    }

    @Test
    void nestedPhasesReportTheirOwnTimeSoThatPhasesAddUpToTheRound() {
        var clock = new Ticking();
        var timings = new ProcessorTimings.Recording(clock);

        timings.round(() -> {
            clock.advance(1);
            timings.phase("writers", () -> {
                clock.advance(5);
                timings.phase("file output", () -> clock.advance(3));
                clock.advance(2);
            });
            timings.phase("validation", () -> clock.advance(4));
        });

        assertThat(timings.report().orElseThrow()).contains("1 round (")
                .contains("round 1: 15.0 ms")
                .containsPattern("writers\\s+7\\.0 ms")
                .containsPattern("file output\\s+3\\.0 ms")
                .containsPattern("validation\\s+4\\.0 ms");
    }

    @Test
    void roundsPluginsAndAggregatesAreReportedSlowestFirst() {
        var clock = new Ticking();
        var timings = new ProcessorTimings.Recording(clock);
        timings.round(() -> {
            timings.aggregate("shop.Order", () -> clock.advance(8));
            timings.aggregate("shop.Product", () -> clock.advance(2));
            timings.plugin(String.class, "writeFrontend", () -> clock.advance(6));
            timings.plugin(String.class, "writeGlobalFiles", () -> clock.advance(1));
            timings.plugin(Integer.class, "writeFrontend", () -> clock.advance(3));
        });
        timings.round(() -> timings.aggregate("shop.Product", () -> clock.advance(9)));

        var report = timings.report().orElseThrow();

        assertThat(report).contains("2 rounds").contains("round 2: 9.0 ms");
        assertThat(report.indexOf("shop.Product")).isLessThan(report.indexOf("shop.Order"));
        assertThat(report).containsPattern("shop\\.Product\\s+11\\.0 ms")
                .contains("String", "7.0 ms (writeFrontend 6.0 ms, writeGlobalFiles 1.0 ms)")
                .contains("Integer", "3.0 ms (writeFrontend 3.0 ms)");
        assertThat(report.indexOf("String")).isLessThan(report.indexOf("Integer"));
    }

    @Test
    void aFailingActionStillRecordsItsTime() {
        var clock = new Ticking();
        var timings = new ProcessorTimings.Recording(clock);

        try {
            timings.round(() -> timings.phase("validation", () -> {
                clock.advance(4);
                throw new IllegalStateException("boom");
            }));
        } catch (IllegalStateException expected) {
            // the report is still produced for the failed build
        }

        assertThat(timings.report().orElseThrow()).containsPattern("validation\\s+4\\.0 ms");
    }

    @Test
    void compilationReportsTimingsAsANoteWhenEnabled() throws IOException {
        var notes = compile("-Aprefab.timings.enabled=true");

        assertThat(notes).singleElement().satisfies(report -> assertThat(report)
                .startsWith("Prefab timings:")
                .contains("manifests", "aggregate writers", "file output", "validation")
                .contains("plugins (inside the phases above)", "DbMigrationPlugin", "shop.Product"));
    }

    @Test
    void compilationReportsNothingByDefault() throws IOException {
        assertThat(compile()).isEmpty();
    }

    private List<String> compile(String... processorOptions) throws IOException {
        var source = module.resolve("src/main/java/shop/Product.java");
        Files.createDirectories(source.getParent());
        Files.writeString(source, """
                package shop;

                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.service.Reference;
                import org.springframework.data.annotation.Id;
                import org.springframework.data.annotation.Version;

                @Aggregate
                public record Product(@Id Reference<Product> id, @Version long version, String name) {
                    @Create
                    public Product(String name) {
                        this(null, 0, name);
                    }
                }
                """);
        var classes = Files.createDirectories(module.resolve("target/classes"));
        var generated = Files.createDirectories(module.resolve("target/generated-sources/annotations"));
        var compiler = ToolProvider.getSystemJavaCompiler();
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        try (var fileManager = compiler.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8)) {
            fileManager.setLocationFromPaths(StandardLocation.CLASS_OUTPUT, List.of(classes));
            fileManager.setLocationFromPaths(StandardLocation.SOURCE_OUTPUT, List.of(generated));
            var options = new ArrayList<>(List.of("-classpath",
                    classes + File.pathSeparator + System.getProperty("java.class.path"), "-proc:full"));
            options.addAll(List.of(processorOptions));
            var task = compiler.getTask(null, fileManager, diagnostics, options, null,
                    fileManager.getJavaFileObjects(source));
            task.setProcessors(List.of(new PrefabProcessor()));
            assertThat(task.call()).as(diagnostics.getDiagnostics()::toString).isTrue();
        }
        return diagnostics.getDiagnostics().stream()
                .filter(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.NOTE)
                .map(diagnostic -> diagnostic.getMessage(null))
                .filter(message -> message.startsWith("Prefab timings"))
                .toList();
    }

    /** A clock that only moves when a test advances it. */
    private static final class Ticking implements ProcessorTimings.Clock {
        private final AtomicLong now = new AtomicLong();

        void advance(long milliseconds) {
            now.addAndGet(milliseconds * MILLISECOND);
        }

        @Override
        public long nanos() {
            return now.get();
        }
    }
}
