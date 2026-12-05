package be.appify.prefab.apiboundary;

import japicmp.cmp.JApiCmpArchive;
import japicmp.cmp.JarArchiveComparator;
import japicmp.cmp.JarArchiveComparatorOptions;
import japicmp.config.Options;
import japicmp.model.JApiClass;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks that the build's binary compatibility check ({@code japicmp-maven-plugin}, TASK-367, TASK-456) enforces the
 * record and enum promises of the <a href="../../../../../../../../backlog/docs/compatibility.md">compatibility
 * policy</a> (TASK-469), by comparing a small "previous release" with a "new release" of a record or enum the way the
 * build compares an API type with the previous release.
 *
 * <p>The record promise is that a minor release adds a component only next to the previous canonical constructor, and
 * never removes, renames or retypes one. An enum keeps every constant. The build catches a break because a record's
 * constructor and accessors, and an enum's constants, are members that the previous release has and the new one lacks.
 * This test pins that, so a japicmp upgrade or option change that stops seeing them fails here rather than silently
 * weakening the policy.</p>
 */
class CompatibilityPromiseTest {
    @TempDir
    Path directory;

    @ParameterizedTest(name = "{0}")
    @MethodSource("compatibleChanges")
    void allowsWhatAMinorReleaseMayDo(String change, String previous, String current) {
        assertThat(isBinaryCompatible(previous, current))
                .as("a minor release may: %s", change)
                .isTrue();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("incompatibleChanges")
    void failsWhatAMinorReleaseMayNotDo(String change, String previous, String current) {
        assertThat(isBinaryCompatible(previous, current))
                .as("a minor release may not: %s", change)
                .isFalse();
    }

    static List<Arguments> compatibleChanges() {
        return List.of(
                Arguments.of("add a record component and keep the previous canonical constructor",
                        "public record Sample(String name) {}",
                        """
                                public record Sample(String name, int size) {
                                    public Sample(String name) {
                                        this(name, 0);
                                    }
                                }
                                """),
                Arguments.of("add an enum constant",
                        "public enum Sample { A, B }",
                        "public enum Sample { A, B, C }"),
                Arguments.of("add an enum constant between existing ones",
                        "public enum Sample { A, C }",
                        "public enum Sample { A, B, C }"));
    }

    static List<Arguments> incompatibleChanges() {
        return List.of(
                Arguments.of("add a record component without keeping the previous canonical constructor",
                        "public record Sample(String name) {}",
                        "public record Sample(String name, int size) {}"),
                Arguments.of("remove a record component",
                        "public record Sample(String name, int size) {}",
                        "public record Sample(String name) {}"),
                Arguments.of("rename a record component",
                        "public record Sample(String name) {}",
                        "public record Sample(String title) {}"),
                Arguments.of("change the type of a record component",
                        "public record Sample(String name) {}",
                        "public record Sample(Integer name) {}"),
                Arguments.of("remove an enum constant",
                        "public enum Sample { A, B }",
                        "public enum Sample { A }"),
                Arguments.of("rename an enum constant",
                        "public enum Sample { A, B }",
                        "public enum Sample { A, C }"));
    }

    private boolean isBinaryCompatible(String previous, String current) {
        var previousJar = jar("previous", previous);
        var currentJar = jar("current", current);

        var options = Options.newDefault();
        options.setOldArchives(List.of(new JApiCmpArchive(previousJar.toFile(), "1.0.0")));
        options.setNewArchives(List.of(new JApiCmpArchive(currentJar.toFile(), "1.1.0")));
        var comparator = new JarArchiveComparator(JarArchiveComparatorOptions.of(options));
        var classes = comparator.compare(options.getOldArchives(), options.getNewArchives());

        return classes.stream().allMatch(JApiClass::isBinaryCompatible);
    }

    private Path jar(String name, String source) {
        var classes = directory.resolve(name + "-classes");
        var sources = directory.resolve(name + "-sources");
        try {
            Files.createDirectories(classes);
            Files.createDirectories(sources);
            var file = sources.resolve("Sample.java");
            Files.writeString(file, source);
            compile(file, classes);
            return pack(name, classes);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot build the " + name + " release of the sample type", e);
        }
    }

    private static void compile(Path source, Path output) throws IOException {
        var compiler = ToolProvider.getSystemJavaCompiler();
        try (StandardJavaFileManager files = compiler.getStandardFileManager(null, null, null)) {
            Iterable<? extends JavaFileObject> units = files.getJavaFileObjects(source);
            var succeeded = compiler.getTask(null, files, null, List.of("-proc:none", "-d", output.toString()), null, units).call();
            assertThat(succeeded).as("the sample type %s compiles", source).isTrue();
        }
    }

    private Path pack(String name, Path classes) throws IOException {
        var jar = directory.resolve(name + ".jar");
        try (var output = new JarOutputStream(Files.newOutputStream(jar)); var walk = Files.walk(classes)) {
            for (var file : walk.filter(Files::isRegularFile).toList()) {
                output.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, output);
                output.closeEntry();
            }
        }
        return jar;
    }
}
