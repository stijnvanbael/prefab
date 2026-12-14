package be.appify.prefab.apiboundary;

import be.appify.prefab.core.api.PrefabApi;
import be.appify.prefab.core.api.PrefabInternal;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMember;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Applies the boundary rules of decision-009 and decision-020 to the annotation processor, the part of Prefab that
 * plugin authors compile against, and to the plugin modules that ship with Prefab.
 */
class PluginApiBoundaryTest {
    private static final String PROCESSOR = "be.appify.prefab.processor.";

    /**
     * Internal processor types and members that the built-in plugin modules still use. Each is a candidate for a
     * stable replacement; until it exists, the plugin modules are versioned together with the processor (the BOM).
     * Adding an entry needs a reason, and an entry nothing uses fails {@link #exceptionsAreStillNeeded()}.
     */
    private static final Map<String, String> BUILT_IN_PLUGIN_EXCEPTIONS = Map.ofEntries(
            // Shared by the messaging platform plugins; the provider SPI of TASK-180 replaces them.
            Map.entry(PROCESSOR + "event.ConsumerWriterSupport", "shared consumer code of the messaging plugins"),
            Map.entry(PROCESSOR + "event.EventBindings", "event topic and platform resolution"),
            Map.entry(PROCESSOR + "event.EventHandlerConfigs", "evaluates @EventHandlerConfig settings"),
            Map.entry(PROCESSOR + "event.EventEvolutionSupport", "event schema evolution rules"),
            Map.entry(PROCESSOR + "event.EventPlatformPluginSupport", "derived messaging platform"),
            Map.entry(PROCESSOR + "event.EventTypeRegistrarWriter", "registers event types per platform"),
            Map.entry(PROCESSOR + "event.PartitioningKeySupport", "partitioning key resolution"),
            Map.entry(PROCESSOR + "event.TopicExpressions", "topic expression parsing"),
            // The format package is internal; the Avro plugin is versioned with the processor.
            Map.entry(PROCESSOR + "format.EventFormats", "format lookup for events"),
            Map.entry(PROCESSOR + "format.SerializationFormatPlugin", "the Avro format implements it"),
            Map.entry(PROCESSOR + "format.StreamStateFormats", "format lookup for stream state"),
            // File output has no stable API yet; plugins write through the processor's own writers.
            Map.entry(PROCESSOR + "BuilderWriter", "writes builder classes"),
            Map.entry(PROCESSOR + "CaseUtil", "naming helpers"),
            Map.entry(PROCESSOR + "CompilerResources", "reads resources of the compilation"),
            Map.entry(PROCESSOR + "FileOutput", "target of generated files"),
            Map.entry(PROCESSOR + "OutputTargetFileOutput", "writes to the main or test output"),
            Map.entry(PROCESSOR + "PrefabConfiguration", "reads -Aprefab.* options"),
            Map.entry(PROCESSOR + "error.NameSuggestions", "adds a did-you-mean hint to unknown-name diagnostics"),
            // Members of PrefabContext that decision-009 does not promise.
            Map.entry(PROCESSOR + "PrefabContext#builderSetterPrefix", "builder style option"),
            Map.entry(PROCESSOR + "PrefabContext#configuration", "reads -Aprefab.* options"),
            Map.entry(PROCESSOR + "PrefabContext#deferEventHandler", "defers handlers to a later round"),
            Map.entry(PROCESSOR + "PrefabContext#plugins", "finds the other plugins"));

    @Test
    void importsTheProcessorAndTheBuiltInPluginModules() {
        var packages = ProcessorArtifacts.all().stream().map(JavaClass::getPackageName).toList();

        assertThat(packages)
                .contains("be.appify.prefab.processor", "be.appify.prefab.processor.frontend",
                        "be.appify.prefab.processor.event.kafka", "be.appify.prefab.processor.event.pubsub",
                        "be.appify.prefab.processor.event.sns", "be.appify.prefab.avro.processor")
                .noneMatch(name -> name.startsWith("be.appify.prefab.processor.thymeleaf"));
    }

    @Test
    void everyPublicTypeHasATier() {
        assertThat(BoundaryRules.untieredTypes(ProcessorArtifacts.all()))
                .as("public processor types without a tier marker; mark the type with @PrefabApi or @PrefabInternal, "
                        + "or its package (package-info.java) when every public type of it has the same tier")
                .isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"PrefabPlugin", "PrefabContext", "ClassManifest", "AggregateManifest",
            "PolymorphicAggregateManifest", "TypeManifest", "VariableManifest", "dbmigration.DataType",
            "frontend.FrontendPlugin", "operation.AggregateOperations", "operation.Operation"})
    void thePluginApiOfDecision009IsMarkedAsApi(String name) {
        var type = ProcessorArtifacts.processor().get(PROCESSOR + name);

        assertThat(Tiers.of(type)).isEqualTo(Tier.API);
    }

    @Test
    void pluginHooksAndManifestAccessorsAreNotMarkedInternal() {
        var internalMembers = Stream.of("PrefabPlugin", "ClassManifest", "AggregateManifest", "TypeManifest",
                        "VariableManifest", "PolymorphicAggregateManifest")
                .map(name -> ProcessorArtifacts.processor().get(PROCESSOR + name))
                .flatMap(type -> type.getMembers().stream())
                .filter(member -> member.isAnnotatedWith(PrefabInternal.class))
                .map(JavaMember::getFullName)
                .toList();

        assertThat(internalMembers).as("members of the plugin API that decision-009 promises").isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"eventElements", "eventElementsIncludingConsumedDependencies",
            "eventElementsFromCurrentCompilation", "streamStateElementsFromCurrentCompilation",
            "avscElementsFromCurrentCompilation", "isFromCurrentCompilation", "processingEnvironment",
            "roundEnvironment", "logError", "logNote", "guard", "frontends", "requestParameterBuilder"})
    void thePluginContextMembersOfThePluginApiAreNotMarkedInternal(String name) {
        var methods = ProcessorArtifacts.processor().get(PROCESSOR + "PrefabContext").getMethods().stream()
                .filter(method -> method.getName().equals(name))
                .toList();

        assertThat(methods).isNotEmpty().noneMatch(method -> method.isAnnotatedWith(PrefabInternal.class));
    }

    @Test
    void publicProcessorTypesOutsideThePluginApiAreInternal() {
        var unexpected = ProcessorArtifacts.all().stream()
                .filter(RuntimeArtifacts::isPublicType)
                .filter(type -> Tiers.of(type) != Tier.API && Tiers.of(type) != Tier.INTERNAL)
                .map(JavaClass::getName)
                .toList();

        assertThat(unexpected).as("the processor has only API and internal types").isEmpty();
    }

    /**
     * The compatibility check selects the plugin API by its markers. japicmp sees a marker on the type or its directly
     * enclosing type, and applies a {@code @PrefabInternal} package marker to all subpackages, so an API type marked
     * any other way would silently drop out of the check (TASK-456).
     */
    @Test
    void pluginApiTypesAreMarkedWhereTheCompatibilityCheckSeesThem() {
        var unseen = ProcessorArtifacts.processor().stream()
                .filter(RuntimeArtifacts::isPublicType)
                .filter(type -> Tiers.of(type) == Tier.API)
                .filter(type -> !markedApi(type) || inInternalPackage(type))
                .map(JavaClass::getName)
                .toList();

        assertThat(unseen)
                .as("mark the type itself with @PrefabApi, outside a package (or parent package) marked @PrefabInternal")
                .isEmpty();
    }

    @Test
    void everyApiInterfaceAndAbstractClassIsClassified() {
        assertThat(BoundaryRules.unclassifiedExtensionTypes(ProcessorArtifacts.all()))
                .as("plugin API interfaces and abstract classes without exactly one of @Implementable and @CallOnly")
                .isEmpty();
        assertThat(BoundaryRules.misplacedClassifications(ProcessorArtifacts.all())).isEmpty();
    }

    @Test
    void pluginApiSignaturesExposeOnlyApiTypes() {
        assertThat(BoundaryRules.signatureViolations(ProcessorArtifacts.all()))
                .as("API signatures must not expose internal processor types")
                .isEmpty();
    }

    @Test
    void builtInPluginModulesDependOnlyOnApiTypesExceptTheListedOnes() {
        var violations = rules().violations();

        assertThat(violations)
                .as("add the type to the plugin API, stop using it, or list it with a reason in "
                        + "BUILT_IN_PLUGIN_EXCEPTIONS")
                .isEmpty();
    }

    @Test
    void exceptionsAreStillNeeded() {
        assertThat(rules().staleExceptions())
                .as("exceptions that no built-in plugin module uses any more; remove them")
                .isEmpty();
    }

    private static boolean markedApi(JavaClass type) {
        return type.isAnnotatedWith(PrefabApi.class)
                || type.getEnclosingClass().filter(enclosing -> enclosing.isAnnotatedWith(PrefabApi.class)).isPresent();
    }

    private static boolean inInternalPackage(JavaClass type) {
        for (var current = Optional.of(type.getPackage()); current.isPresent(); current = current.get().getParent()) {
            if (current.get().isAnnotatedWith(PrefabInternal.class)) {
                return true;
            }
        }
        return false;
    }

    private static PluginDependencyRules rules() {
        return new PluginDependencyRules(ProcessorArtifacts.processor(), ProcessorArtifacts.pluginModules(),
                BUILT_IN_PLUGIN_EXCEPTIONS);
    }
}
