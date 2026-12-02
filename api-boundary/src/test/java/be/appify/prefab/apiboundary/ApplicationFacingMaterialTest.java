package be.appify.prefab.apiboundary;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Application-facing material (the example applications, the benchmark task sources, the recipes and the agent
 * cheat sheet) may only refer to API and incubating types. Small models copy whatever they find there.
 */
class ApplicationFacingMaterialTest {
    private static final Path ROOT = Path.of("..").toAbsolutePath().normalize();
    private final ReferenceScan scan = new ReferenceScan(RuntimeArtifacts.classes());

    @Test
    void exampleApplicationsDependOnlyOnApplicationFacingTypes() {
        var sources = javaFiles(ROOT.resolve("examples"));

        assertThat(scan.violations(sources, ROOT)).isEmpty();
    }

    @Test
    void benchmarkTasksDependOnlyOnApplicationFacingTypes() {
        var sources = javaFiles(ROOT.resolve("benchmark/tasks"));

        assertThat(scan.violations(sources, ROOT)).isEmpty();
    }

    @Test
    void recipesAndCheatSheetReferToApplicationFacingTypesOnly() {
        var docs = Stream.concat(
                Stream.of(ROOT.resolve("backlog/docs/agent-cheat-sheet.md")),
                files(ROOT.resolve("backlog/docs/recipes"), ".md"));

        assertThat(scan.violations(docs, ROOT)).isEmpty();
    }

    @Test
    void generatedAgentContextNamesApplicationFacingTypesOnly() {
        var renderer = files(ROOT.resolve("annotation-processor/src/main/java/be/appify/prefab/processor/agent"), ".java");

        assertThat(scan.namedTypeViolations(renderer, ROOT)).isEmpty();
    }

    private static Stream<Path> javaFiles(Path directory) {
        return files(directory, ".java")
                .filter(file -> !file.toString().contains("/target/"));
    }

    private static Stream<Path> files(Path directory, String extension) {
        assertThat(directory).as("directory with application-facing material").isDirectory();
        try (var walk = Files.walk(directory)) {
            return walk.filter(Files::isRegularFile)
                    .filter(file -> file.toString().endsWith(extension))
                    .toList().stream();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list " + directory, e);
        }
    }
}
