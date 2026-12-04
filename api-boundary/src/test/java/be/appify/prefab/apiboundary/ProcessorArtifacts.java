package be.appify.prefab.apiboundary;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.ArrayList;
import java.util.List;

/**
 * The classes of the annotation processor and of the plugin modules that ship with it: what a plugin author compiles
 * against (the processor) and the plugins that Prefab itself provides on top of it.
 *
 * <p>The REST and Thymeleaf frontends are not part of this set: the REST frontend is being extracted from the
 * processor (TASK-412) and the Thymeleaf frontend is incubating as a whole (decision-020).</p>
 */
final class ProcessorArtifacts {
    /** Maven artifact id of the annotation processor, without the {@code prefab-} prefix. */
    static final String PROCESSOR = "annotation-processor";

    /** Maven artifact ids of the built-in plugin modules that are separate from the processor. */
    static final List<String> PLUGIN_MODULES = List.of("kafka", "pubsub", "sns-sqs", "avro-processor");

    /**
     * The plugin modules that also hold the runtime of their platform (TASK-447). Only their processor plugin, in
     * {@code be.appify.prefab.processor}, belongs to the processor side; the rest is covered by
     * {@link RuntimeArtifacts}.
     */
    private static final List<String> MIXED_MODULES = List.of("kafka", "pubsub", "sns-sqs");

    private static volatile JavaClasses cachedProcessor;
    private static volatile JavaClasses cachedPluginModules;
    private static volatile JavaClasses cachedAll;

    private ProcessorArtifacts() {
    }

    /** Returns the classes of the annotation processor. */
    static JavaClasses processor() {
        var result = cachedProcessor;
        if (result == null) {
            result = importArtifacts(List.of(PROCESSOR));
            cachedProcessor = result;
        }
        return result;
    }

    /** Returns the classes of the built-in plugin modules that are separate from the processor. */
    static JavaClasses pluginModules() {
        var result = cachedPluginModules;
        if (result == null) {
            result = importArtifacts(PLUGIN_MODULES);
            cachedPluginModules = result;
        }
        return result;
    }

    /** Returns the classes of the annotation processor and of the built-in plugin modules. */
    static JavaClasses all() {
        var result = cachedAll;
        if (result == null) {
            var artifacts = new ArrayList<>(List.of(PROCESSOR));
            artifacts.addAll(PLUGIN_MODULES);
            result = importArtifacts(artifacts);
            cachedAll = result;
        }
        return result;
    }

    private static JavaClasses importArtifacts(List<String> artifacts) {
        return new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .withImportOption(location -> location.asURI() != null
                        && ArtifactLocations.artifactOf(location.asURI()).filter(artifacts::contains).isPresent())
                .withImportOption(location -> ArtifactLocations.artifactOf(location.asURI())
                        .filter(MIXED_MODULES::contains)
                        .map(artifact -> location.asURI().toString().contains("/be/appify/prefab/processor/"))
                        .orElse(true))
                .importPackages("be.appify.prefab");
    }
}
