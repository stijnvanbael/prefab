package be.appify.prefab.processor;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.Optional;
import javax.tools.StandardLocation;

/**
 * Where the build of a module keeps what Prefab writes outside the compiler's source output: the incremental state and
 * the generated test sources.
 *
 * <p>The build directory is the parent of the class output when that is {@code classes} or {@code test-classes}, which
 * is where Maven puts it whatever {@code project.build.directory} is; otherwise (an IDE with its own output folders,
 * a compilation without file output) it is {@code target} below the module root. The test sources go to
 * {@code prefab-test-sources} in the build directory, unless the option {@code prefab.testSources.dir} names another
 * directory, absolute or relative to the module root.
 *
 * @param buildDirectory       the build directory of the module
 * @param testSourcesDirectory the directory that receives the generated test sources
 */
record BuildLayout(Path buildDirectory, Path testSourcesDirectory) {
    static final String TEST_SOURCES_OPTION = "prefab.testSources.dir";

    private static final String DEFAULT_BUILD_DIRECTORY = "target";
    private static final String TEST_SOURCES_DIRECTORY = "prefab-test-sources";
    private static final String PROBE_RESOURCE = "prefab-layout-probe";

    static BuildLayout of(PrefabContext context, Path root) {
        var environment = context.processingEnvironment();
        return of(root, environment.getOptions(), classOutput(context));
    }

    static BuildLayout of(Path root, Map<String, String> options, Optional<Path> classOutput) {
        var buildDirectory = classOutput.filter(BuildLayout::isMavenClassOutput)
                .map(Path::getParent)
                .orElseGet(() -> root.resolve(DEFAULT_BUILD_DIRECTORY));
        var testSources = Optional.ofNullable(options.get(TEST_SOURCES_OPTION))
                .filter(value -> !value.isBlank())
                .map(value -> root.resolve(value.strip()))
                .orElseGet(() -> buildDirectory.resolve(TEST_SOURCES_DIRECTORY));
        return new BuildLayout(buildDirectory.normalize(), testSources.normalize());
    }

    private static boolean isMavenClassOutput(Path classOutput) {
        var name = String.valueOf(classOutput.getFileName());
        return classOutput.getParent() != null && (name.equals("classes") || name.equals("test-classes"));
    }

    private static Optional<Path> classOutput(PrefabContext context) {
        try {
            var probe = context.processingEnvironment().getFiler()
                    .getResource(StandardLocation.CLASS_OUTPUT, "", PROBE_RESOURCE).toUri();
            return "file".equals(probe.getScheme())
                    ? Optional.ofNullable(Paths.get(probe).getParent())
                    : Optional.empty();
        } catch (IOException | RuntimeException unavailable) {
            // Not every compiler has a file system class output (an in-memory one, for example).
            return Optional.empty();
        }
    }
}
