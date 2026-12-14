package be.appify.prefab.processor;

import java.io.File;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The generated test helpers follow the build directory of the project instead of a hard-coded {@code target/}, so
 * that a project with another {@code project.build.directory} still finds them.
 */
class TestSourcesLocationTest {
    private static final String HELPER = "shop/OrderCreatedAssert.java";

    @TempDir
    Path module;

    @Test
    void writesTheTestSourcesBelowTheBuildDirectoryOfTheClassOutput() throws IOException {
        compile(module.resolve("build/out/classes"), List.of());

        assertThat(module.resolve("build/out/prefab-test-sources").resolve(HELPER)).exists();
        assertThat(module.resolve("target")).doesNotExist();
    }

    @Test
    void keepsTheIncrementalStateInTheBuildDirectoryToo() throws IOException {
        compile(module.resolve("build/out/classes"), List.of());

        assertThat(module.resolve("build/out/prefab/test-sources-main.json")).exists();
    }

    @Test
    void usesTheTargetDirectoryOfTheModuleWhenTheClassOutputIsNotAMavenOne() throws IOException {
        compile(module.resolve("out/production/app"), List.of());

        assertThat(module.resolve("target/prefab-test-sources").resolve(HELPER)).exists();
    }

    @Test
    void usesTheDirectoryOfTheOptionInsteadOfTheBuildDirectory() throws IOException {
        compile(module.resolve("build/out/classes"), List.of("-Aprefab.testSources.dir=generated/tests"));

        assertThat(module.resolve("generated/tests").resolve(HELPER)).exists();
        assertThat(module.resolve("build/out/prefab-test-sources")).doesNotExist();
    }

    @Test
    void removesAHelperFromTheOptionDirectoryWhenItsSourceIsDeleted() throws IOException {
        var classes = module.resolve("build/out/classes");
        var options = List.of("-Aprefab.testSources.dir=generated/tests");
        compile(classes, options, source("OrderCreated"), source("OrderShipped"));
        Files.delete(source("OrderCreated"));

        compile(classes, options, source("OrderShipped"));

        assertThat(module.resolve("generated/tests/shop/OrderCreatedAssert.java")).doesNotExist();
        assertThat(module.resolve("generated/tests/shop/OrderShippedAssert.java")).exists();
    }

    private void compile(Path classes, List<String> processorOptions) throws IOException {
        compile(classes, processorOptions, source("OrderCreated"));
    }

    private Path source(String event) throws IOException {
        var file = module.resolve("src/main/java/shop").resolve(event + ".java");
        if (!Files.exists(file)) {
            Files.createDirectories(file.getParent());
            Files.writeString(file, """
                    package shop;

                    import be.appify.prefab.core.annotations.Event;
                    import be.appify.prefab.core.annotations.PartitioningKey;

                    @Event(topic = "orders.%s")
                    public record %s(@PartitioningKey String id) {
                    }
                    """.formatted(event.toLowerCase(Locale.ROOT), event));
        }
        return file;
    }

    private void compile(Path classes, List<String> processorOptions, Path... sources) throws IOException {
        Files.createDirectories(classes);
        var generatedSources = Files.createDirectories(classes.resolveSibling("generated-sources"));
        var compiler = ToolProvider.getSystemJavaCompiler();
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        try (var fileManager = compiler.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8)) {
            fileManager.setLocationFromPaths(StandardLocation.CLASS_OUTPUT, List.of(classes));
            fileManager.setLocationFromPaths(StandardLocation.SOURCE_OUTPUT, List.of(generatedSources));
            var options = new ArrayList<>(List.of("-classpath",
                    classes + File.pathSeparator + System.getProperty("java.class.path"), "-proc:full"));
            options.addAll(processorOptions);
            var output = new StringWriter();
            var task = compiler.getTask(output, fileManager, diagnostics, options, null,
                    fileManager.getJavaFileObjects(sources));
            task.setProcessors(List.of(new PrefabProcessor()));
            assertThat(task.call()).as(() -> output + diagnostics.getDiagnostics().toString()).isTrue();
        }
    }
}
