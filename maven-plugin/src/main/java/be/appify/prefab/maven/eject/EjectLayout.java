package be.appify.prefab.maven.eject;

import java.nio.file.Path;
import org.apache.maven.project.MavenProject;

/**
 * The directories an ejection reads from and writes to.
 *
 * @param baseDirectory       the project directory, used to show paths relative to it
 * @param buildDirectory      the build directory, normally {@code target}
 * @param sourceDirectory     where the main sources of the project are
 * @param testSourceDirectory where the test sources of the project are
 * @param resourcesDirectory  where the main resources of the project are
 */
public record EjectLayout(
        Path baseDirectory,
        Path buildDirectory,
        Path sourceDirectory,
        Path testSourceDirectory,
        Path resourcesDirectory
) {
    private static final String COMPILER_OUTPUT = "classes";

    /**
     * Reads the layout of a Maven project.
     *
     * @param project the project
     * @return its layout
     */
    public static EjectLayout of(MavenProject project) {
        var base = project.getBasedir().toPath();
        var resources = project.getResources().stream()
                .map(resource -> Path.of(resource.getDirectory()))
                .findFirst()
                .orElseGet(() -> base.resolve("src/main/resources"));
        return new EjectLayout(
                base,
                Path.of(project.getBuild().getDirectory()),
                Path.of(project.getBuild().getSourceDirectory()),
                Path.of(project.getBuild().getTestSourceDirectory()),
                resources);
    }

    /** @return the directory the compiler writes classes and the resources of the processor to */
    Path compilerOutput() {
        return buildDirectory.resolve(COMPILER_OUTPUT);
    }

    /** @return the directory the processor writes generated main sources to */
    Path generatedSources() {
        return buildDirectory.resolve("generated-sources").resolve("annotations");
    }

    /** @return the directory the compiler writes generated test sources to */
    Path generatedTestSources() {
        return buildDirectory.resolve("generated-test-sources").resolve("test-annotations");
    }

    /** @return the directory the processor writes test clients, assertions and conformance tests to */
    Path prefabTestSources() {
        return buildDirectory.resolve("prefab-test-sources");
    }

    Path relative(Path path) {
        return path.startsWith(baseDirectory) ? baseDirectory.relativize(path) : path;
    }
}
