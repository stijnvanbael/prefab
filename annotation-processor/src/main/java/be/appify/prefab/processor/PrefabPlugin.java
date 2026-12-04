package be.appify.prefab.processor;

import be.appify.prefab.core.api.PrefabApi;
import be.appify.prefab.processor.dbmigration.DataType;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.TypeName;
import com.palantir.javapoet.TypeSpec;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Interface for Prefab plugins to extend functionality.
 *
 * <p>Plugins are discovered with {@link java.util.ServiceLoader} and executed in the deterministic order defined by
 * {@link #EXECUTION_ORDER}, independent of the order in which jars appear on the processor path. Every hook has a
 * no-op default, so a plugin only overrides the hooks it needs. A member added to a generated controller, service,
 * repository or test client must not duplicate a member contributed by Prefab or another plugin; a duplicate is
 * reported as a compiler error that names both contributors.
 */
@PrefabApi
public interface PrefabPlugin {

    /** The {@link #order()} of every built-in Prefab plugin. */
    int DEFAULT_ORDER = 0;

    /**
     * Execution order of plugins: ascending {@link #order()}, then ascending fully-qualified class name. The class
     * name tie-break makes generated output independent of classpath order.
     */
    Comparator<PrefabPlugin> EXECUTION_ORDER = Comparator.comparingInt(PrefabPlugin::order)
            .thenComparing(plugin -> plugin.getClass().getName());

    /**
     * Relative execution order of this plugin. Plugins with a lower value run first, so their contributions appear
     * earlier in generated types and win "first non-empty result" hooks such as {@link #requestBodyParameter}.
     * Built-in plugins use {@link #DEFAULT_ORDER}; return a positive value to run after them or a negative value to
     * run before them.
     *
     * @return the execution order of this plugin; {@link #DEFAULT_ORDER} unless overridden
     */
    default int order() {
        return DEFAULT_ORDER;
    }

    /**
     * Initialize the plugin with the given context.
     *
     * @param context
     *        The PrefabContext providing access to processing environment and utilities.
     */
    default void initContext(PrefabContext context) {
    }

    /**
     * Finalizes resources after the last successful processing round. Do not generate Java types
     * for the current compilation here: javac will not process them in another round.
     */
    default void finishProcessing() {
    }

    /**
     * Write controller code for the given manifest.
     *
     * @param manifest
     *         The aggregate manifest.
     * @param builder
     *         The TypeSpec builder for the controller.
     */
    default void writeController(AggregateManifest manifest, TypeSpec.Builder builder) {
    }

    /**
     * Get service dependencies for the given manifest.
     *
     * @param manifest
     *         The aggregate manifest.
     * @return A set of TypeNames representing the service dependencies.
     */
    default Set<TypeName> getServiceDependencies(AggregateManifest manifest) {
        return Collections.emptySet();
    }

    /**
     * Write service code for the given manifest.
     *
     * @param manifest
     *         The aggregate manifest.
     * @param builder
     *         The TypeSpec builder for the service.
     */
    default void writeService(AggregateManifest manifest, TypeSpec.Builder builder) {
    }

    /**
     * Write event source files during the first processing round.
     *
     * <p>Implementations that generate event types (e.g. from AVSC schemas) must override this method.
     * Event files are generated before aggregate code so that the generated types are available
     * as compiled symbols when aggregate-level code generation runs in round 2.
     */
    default void writeEventFiles() {
    }

    /**
     * Write additional files based on the given manifests.
     *
     * @param manifests
     *         The list of aggregate manifests.
     */
    default void writeAdditionalFiles(List<AggregateManifest> manifests) {
    }

    /**
     * Write additional files for polymorphic aggregate manifests. Called in addition to
     * {@link #writeAdditionalFiles(List)} so that plugins can process both regular and polymorphic aggregates
     * together.
     *
     * @param manifests
     *         The list of regular aggregate manifests (already filtered to those with {@code @DbMigration}).
     * @param polymorphicManifests
     *         The list of polymorphic aggregate manifests.
     */
    default void writeAdditionalFiles(List<AggregateManifest> manifests, List<PolymorphicAggregateManifest> polymorphicManifests) {
        writeAdditionalFiles(manifests);
    }

    /**
     * Declares which event scope should cause {@link #writeAdditionalFiles(List)} to run again when
     * event discovery changes.
     *
     * <p>The default is the safe local-only scope for plugins that generate code owned by the
     * current module. Plugins that intentionally generate infrastructure for consumed dependency
     * events must override this and opt into the broader scope explicitly.
     *
     * @return the event scope relevant to this plugin's additional-file generation
     */
    default PrefabContext.EventScope additionalFileEventScope() {
        return PrefabContext.EventScope.CURRENT_COMPILATION;
    }

    /**
     * Write files that depend on the complete set of all resolved aggregate roots across all processing rounds.
     * Called exactly once, after all deferred aggregates have been resolved.
     *
     * @param manifests
     *         All resolved regular aggregate manifests across all rounds.
     * @param polymorphicManifests
     *         All resolved polymorphic aggregate manifests across all rounds.
     */
    default void writeGlobalFiles(List<AggregateManifest> manifests, List<PolymorphicAggregateManifest> polymorphicManifests) {
    }

    /**
     * Write service code for the given polymorphic aggregate manifest.
     *
     * @param manifest
     *         The polymorphic aggregate manifest.
     * @param builder
     *         The TypeSpec builder for the service.
     */
    default void writePolymorphicService(PolymorphicAggregateManifest manifest, TypeSpec.Builder builder) {
    }

    /**
     * Write controller code for the given polymorphic aggregate manifest.
     *
     * @param manifest
     *         The polymorphic aggregate manifest.
     * @param builder
     *         The TypeSpec builder for the controller.
     */
    default void writePolymorphicController(PolymorphicAggregateManifest manifest, TypeSpec.Builder builder) {
    }

    /**
     * Get additional service dependencies for a polymorphic aggregate (beyond the parent repository).
     *
     * @param manifest
     *         The polymorphic aggregate manifest.
     * @return A set of TypeNames representing extra service dependencies.
     */
    default Set<TypeName> getPolymorphicServiceDependencies(PolymorphicAggregateManifest manifest) {
        return Collections.emptySet();
    }

    /**
     * Write test REST client code for the given polymorphic aggregate manifest.
     *
     * @param manifest
     *         The polymorphic aggregate manifest.
     * @param builder
     *         The TypeSpec builder for the test client.
     */
    default void writePolymorphicTestClient(PolymorphicAggregateManifest manifest, TypeSpec.Builder builder) {
    }

    /**
     * Write repository code for the given manifest.
     *
     * @param manifest
     *         The aggregate manifest.
     * @param builder
     *         The TypeSpec builder for the repository.
     */
    default void writeRepository(AggregateManifest manifest, TypeSpec.Builder builder) {
    }

    /**
     * Write test REST client code for the given manifest.
     *
     * @param manifest
     *         The aggregate manifest.
     * @param builder
     *         The TypeSpec builder for the test client.
     */
    default void writeTestClient(AggregateManifest manifest, TypeSpec.Builder builder) {
    }

    /**
     * Optionally adds a request body parameter for the given variable.
     *
     * @param parameter
     *         The variable manifest.
     * @return An optional ParameterSpec for the request body.
     */
    default Optional<ParameterSpec> requestBodyParameter(VariableManifest parameter) {
        return Optional.empty();
    }

    /**
     * Optionally adds a request method parameter for the given variable.
     *
     * @param parameter
     *         The variable manifest.
     * @return An optional ParameterSpec for the request method.
     */
    default Optional<ParameterSpec> requestMethodParameter(VariableManifest parameter) {
        return Optional.empty();
    }

    /**
     * Optionally maps a request parameter for the given variable.
     *
     * @param parameter
     *         The variable manifest.
     * @return An optional CodeBlock for mapping the request parameter.
     */
    default Optional<CodeBlock> mapRequestParameter(VariableManifest parameter) {
        return Optional.empty();
    }

    /**
     * Optionally provides a database {@link DataType} for a field whose type is annotated with
     * {@link be.appify.prefab.core.annotations.CustomType}.
     *
     * <p>If this method returns a non-empty {@code Optional}, the returned {@code DataType} is used to generate the
     * corresponding database column. If all plugins return {@code Optional.empty()}, the field is skipped and no
     * column is generated.
     *
     * @param type
     *         the {@link TypeManifest} of the custom field type
     * @return an {@code Optional} containing the SQL {@code DataType}, or empty if this plugin does not handle the
     *         type
     */
    default Optional<DataType> dataTypeOf(TypeManifest type) {
        return Optional.empty();
    }

    /**
     * Optionally provides the Avro schema {@link CodeBlock} for a field whose type is annotated with
     * {@link be.appify.prefab.core.annotations.CustomType}.
     *
     * <p>The returned {@code CodeBlock} must evaluate to an {@code org.apache.avro.Schema} at runtime.
     * If all plugins return {@code Optional.empty()}, the field is omitted from the generated Avro schema.
     *
     * @param type
     *         the {@link TypeManifest} of the custom field type
     * @return an {@code Optional} containing the {@code CodeBlock} that produces the Avro {@code Schema}, or empty if
     *         this plugin does not handle the type
     * @deprecated implement {@link be.appify.prefab.processor.format.SerializationFormatPlugin#customType} for the
     *         Avro format instead
     */
    @Deprecated
    default Optional<CodeBlock> avroSchemaOf(TypeManifest type) {
        return Optional.empty();
    }

    /**
     * Optionally provides a {@link CodeBlock} that serialises a value of a
     * {@link be.appify.prefab.core.annotations.CustomType}-annotated type to an Avro-compatible object.
     *
     * <p>The returned {@code CodeBlock} must produce the Avro-compatible value (e.g. a {@code String} or a
     * {@code GenericRecord}). If all plugins return {@code Optional.empty()}, the field is skipped during
     * serialisation.
     *
     * @param type
     *         the {@link TypeManifest} of the custom field type
     * @param value
     *         a {@code CodeBlock} that evaluates to the Java-side field value
     * @return an {@code Optional} containing the serialisation {@code CodeBlock}, or empty if this plugin does not
     *         handle the type
     * @deprecated implement {@link be.appify.prefab.processor.format.SerializationFormatPlugin#customType} for the
     *         Avro format instead
     */
    @Deprecated
    default Optional<CodeBlock> toAvroValueOf(TypeManifest type, CodeBlock value) {
        return Optional.empty();
    }

    /**
     * Optionally provides a {@link CodeBlock} that deserialises an Avro value back to a value of a
     * {@link be.appify.prefab.core.annotations.CustomType}-annotated type.
     *
     * <p>The returned {@code CodeBlock} must produce the Java-side field value. If all plugins return
     * {@code Optional.empty()}, the field is skipped during deserialisation (the field is set to {@code null}).
     *
     * @param type
     *         the {@link TypeManifest} of the custom field type
     * @param value
     *         a {@code CodeBlock} that evaluates to the raw Avro value (e.g. a {@code String} or a
     *         {@code GenericRecord})
     * @return an {@code Optional} containing the deserialisation {@code CodeBlock}, or empty if this plugin does not
     *         handle the type
     * @deprecated implement {@link be.appify.prefab.processor.format.SerializationFormatPlugin#customType} for the
     *         Avro format instead
     */
    @Deprecated
    default Optional<CodeBlock> fromAvroValueOf(TypeManifest type, CodeBlock value) {
        return Optional.empty();
    }
}
