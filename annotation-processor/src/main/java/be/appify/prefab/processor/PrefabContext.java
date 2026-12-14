package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.StreamState;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.EventHandler;
import be.appify.prefab.core.annotations.Events;
import be.appify.prefab.core.annotations.OutputTarget;
import be.appify.prefab.core.api.PrefabApi;
import be.appify.prefab.core.api.PrefabInternal;
import be.appify.prefab.core.util.FullTextLanguages;
import be.appify.prefab.processor.error.ErrorReporter;
import be.appify.prefab.processor.error.ProcessingGuard;
import be.appify.prefab.processor.frontend.Frontends;
import io.micrometer.observation.ObservationRegistry;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.DeclaredType;
import javax.tools.Diagnostic;

/**
 * Context class providing access to processing environment, plugins, and utilities during annotation processing.
 */
@PrefabApi
public class PrefabContext {
    /**
     * Selects which event set a plugin wants to inspect.
     */
    public enum EventScope {
        CURRENT_COMPILATION,
        CURRENT_COMPILATION_AND_CONSUMED_DEPENDENCIES
    }

    private final ProcessingEnvironment processingEnvironment;
    private final ErrorReporter errorReporter;
    private final ProcessingGuard guard;
    private final RequestParameterBuilder requestParameterBuilder;
    private final List<PrefabPlugin> plugins;
    private final RequestParameterMapper requestParameterMapper;
    private final RoundEnvironment roundEnvironment;
    private final Set<ExecutableElement> inheritedDeferredEventHandlers;
    private final Set<ExecutableElement> newlyDeferredEventHandlers = new LinkedHashSet<>();
    private final Set<String> currentCompilationTypeNames;
    private final GenerateAnnotationValidator generateAnnotationValidator;
    private final PrefabConfiguration configuration;
    private Frontends frontends;
    private final IncrementalBuildState incrementalState;

    // Memoized per-round event views; each computed at most once per PrefabContext instance.
    private List<TypeElement> memoizedCurrentCompilationEventElements;
    private List<TypeElement> memoizedCurrentAndConsumedEventElements;

    // Cached plugin override registries per TypeElement
    private final Map<String, PluginOverrideRegistry> pluginOverridesByType = new HashMap<>();

    /**
     * Constructs a PrefabContext.
     *
     * @param processingEnvironment
     *         the processing environment
     * @param plugins
     *         the list of Prefab plugins
     * @param roundEnvironment
     *         the round environment
     */
    @PrefabInternal
    public PrefabContext(
            ProcessingEnvironment processingEnvironment,
            List<PrefabPlugin> plugins,
            RoundEnvironment roundEnvironment
    ) {
        this(processingEnvironment, plugins, roundEnvironment, Set.of(), Set.of());
    }

    /**
     * Constructs a PrefabContext with event handlers deferred from a previous round.
     *
     * @param processingEnvironment
     *         the processing environment
     * @param plugins
     *         the list of Prefab plugins
     * @param roundEnvironment
     *         the round environment
     * @param inheritedDeferredEventHandlers
     *         event handlers deferred from a previous processing round
     */
    @PrefabInternal
    public PrefabContext(
            ProcessingEnvironment processingEnvironment,
            List<PrefabPlugin> plugins,
            RoundEnvironment roundEnvironment,
            Set<ExecutableElement> inheritedDeferredEventHandlers
    ) {
        this(processingEnvironment, plugins, roundEnvironment, inheritedDeferredEventHandlers, Set.of());
    }

    /**
     * Constructs a PrefabContext with event handlers deferred from a previous round and all known
     * type names that belong to the current compilation (across rounds).
     *
     * @param processingEnvironment
     *         the processing environment
     * @param plugins
     *         the list of Prefab plugins
     * @param roundEnvironment
     *         the round environment
     * @param inheritedDeferredEventHandlers
     *         event handlers deferred from a previous processing round
     * @param currentCompilationTypeNames
     *         all type names seen as root elements in this compilation
     */
    @PrefabInternal
    public PrefabContext(
            ProcessingEnvironment processingEnvironment,
            List<PrefabPlugin> plugins,
            RoundEnvironment roundEnvironment,
            Set<ExecutableElement> inheritedDeferredEventHandlers,
            Set<String> currentCompilationTypeNames
    ) {
        this(processingEnvironment, plugins, roundEnvironment, inheritedDeferredEventHandlers,
                currentCompilationTypeNames, new IncrementalBuildState());
    }

    PrefabContext(
            ProcessingEnvironment processingEnvironment, List<PrefabPlugin> plugins, RoundEnvironment roundEnvironment,
            Set<ExecutableElement> inheritedDeferredEventHandlers, Set<String> currentCompilationTypeNames,
            IncrementalBuildState incrementalState
    ) {
        this.incrementalState = incrementalState;
        this.processingEnvironment = processingEnvironment;
        this.errorReporter = new ErrorReporter(processingEnvironment);
        this.guard = new ProcessingGuard(errorReporter);
        this.plugins = plugins;
        this.roundEnvironment = roundEnvironment;
        this.inheritedDeferredEventHandlers = Set.copyOf(inheritedDeferredEventHandlers);
        this.currentCompilationTypeNames = Set.copyOf(currentCompilationTypeNames);
        this.generateAnnotationValidator = new GenerateAnnotationValidator(processingEnvironment);
        this.configuration = new PrefabConfiguration(processingEnvironment.getOptions(),
                isOnClasspath(processingEnvironment, ObservationRegistry.class));
        requestParameterBuilder = new RequestParameterBuilder(plugins, processingEnvironment);
        requestParameterMapper = new RequestParameterMapper(plugins);
    }

    /**
     * Gets the frontends on the processor path, with the default policy each one applies in this compilation.
     *
     * @return the frontends
     */
    public Frontends frontends() {
        if (frontends == null) {
            frontends = Frontends.of(this);
        }
        return frontends;
    }

    IncrementalBuildState incrementalState() {
        return incrementalState;
    }

    /**
     * Gets the reporter used to emit compiler diagnostics.
     *
     * @return the error reporter
     */
    @PrefabInternal
    public ErrorReporter errorReporter() {
        return errorReporter;
    }

    /**
     * Gets the failure boundary that converts exceptions from processor and plugin code into diagnostics.
     *
     * @return the processing guard
     */
    public ProcessingGuard guard() {
        return guard;
    }

    /**
     * Calls a plugin hook that returns a value. A failure is reported as a diagnostic that names the plugin and
     * aborts work on the element being processed.
     *
     * @param plugin  the plugin to call
     * @param element the element being processed
     * @param hook    the plugin call
     * @param <T>     the result type
     * @return the hook's result
     */
    @PrefabInternal
    public <T> T callPlugin(PrefabPlugin plugin, Element element, Supplier<T> hook) {
        return guard.callOrAbort("plugin " + plugin.getClass().getName(), element, hook);
    }

    /**
     * Gets the RequestParameterBuilder.
     *
     * @return the RequestParameterBuilder
     */
    public RequestParameterBuilder requestParameterBuilder() {
        return requestParameterBuilder;
    }

    /**
     * Gets the ProcessingEnvironment.
     *
     * @return the ProcessingEnvironment
     */
    public ProcessingEnvironment processingEnvironment() {
        return processingEnvironment;
    }

    /**
     * Gets the RoundEnvironment.
     *
     * @return the RoundEnvironment
     */
    public RoundEnvironment roundEnvironment() {
        return roundEnvironment;
    }

    /**
     * Gets the list of Prefab plugins.
     *
     * @return the list of Prefab plugins
     */
    @PrefabInternal
    public List<PrefabPlugin> plugins() {
        return plugins;
    }

    /**
     * Gets the RequestParameterMapper.
     *
     * @return the RequestParameterMapper
     */
    @PrefabInternal
    public RequestParameterMapper requestParameterMapper() {
        return requestParameterMapper;
    }

    /**
     * Returns the event handlers that were deferred from a previous processing round.
     *
     * @return inherited deferred event handlers
     */
    @PrefabInternal
    public Set<ExecutableElement> inheritedDeferredEventHandlers() {
        return inheritedDeferredEventHandlers;
    }

    /**
     * Defers an event handler to the next processing round.
     * Call this when the concrete type for an {@code @Avsc} event is not yet available.
     *
     * @param handler
     *         event handler method to defer
     */
    @PrefabInternal
    public void deferEventHandler(ExecutableElement handler) {
        newlyDeferredEventHandlers.add(handler);
    }

    /**
     * Returns the event handlers that were deferred during this processing round.
     * These should be passed to the next round's {@link PrefabContext}.
     *
     * @return newly deferred event handlers
     */
    @PrefabInternal
    public Set<ExecutableElement> newlyDeferredEventHandlers() {
        return Set.copyOf(newlyDeferredEventHandlers);
    }

    /**
     * Returns event type elements that belong to the current compilation only.
     *
     * <p>This is the safe default for plugin authors generating local code or test support. It
     * includes both source-declared {@link Event} types and records generated from
     * {@link Avsc}-annotated contracts in the current compilation.
     *
     * @return deduplicated stream of current-compilation event types
     */
    public Stream<TypeElement> eventElements() {
        return eventElements(EventScope.CURRENT_COMPILATION);
    }

    /**
     * Returns event type elements for the requested scope.
     *
     * @param scope
     *         event discovery scope
     * @return deduplicated stream of matching event types
     */
    public Stream<TypeElement> eventElements(EventScope scope) {
        return switch (scope) {
            case CURRENT_COMPILATION -> currentCompilationEventElements().stream();
            case CURRENT_COMPILATION_AND_CONSUMED_DEPENDENCIES ->
                    currentAndConsumedEventElements().stream();
        };
    }

    /**
     * Returns event types from the current compilation plus dependency events consumed through local
     * {@link EventHandler} signatures.
     *
     * <p>Use this explicit opt-in when a plugin must generate infrastructure for dependency events,
     * such as producer or documentation artefacts.
     *
     * @return deduplicated stream of local and consumed dependency event types
     */
    public Stream<TypeElement> eventElementsIncludingConsumedDependencies() {
        return eventElements(EventScope.CURRENT_COMPILATION_AND_CONSUMED_DEPENDENCIES);
    }

    private List<TypeElement> currentCompilationEventElements() {
        if (memoizedCurrentCompilationEventElements == null) {
            memoizedCurrentCompilationEventElements = computeCurrentCompilationEventElements();
        }
        return memoizedCurrentCompilationEventElements;
    }

    private List<TypeElement> currentAndConsumedEventElements() {
        if (memoizedCurrentAndConsumedEventElements == null) {
            memoizedCurrentAndConsumedEventElements = computeCurrentAndConsumedEventElements();
        }
        return memoizedCurrentAndConsumedEventElements;
    }

    private List<TypeElement> computeCurrentCompilationEventElements() {
        var annotated = roundEnvironment.getElementsAnnotatedWithAny(
                        Set.of(Event.class, Events.class))
                .stream()
                .map(e -> (TypeElement) e);

        var avscGenerated = roundEnvironment.getRootElements()
                .stream()
                .filter(e -> e.getKind() == ElementKind.RECORD)
                .map(e -> (TypeElement) e)
                .filter(r -> r.getInterfaces().stream()
                        .map(i -> (TypeElement) ((DeclaredType) i).asElement())
                        .anyMatch(i -> i.getAnnotation(Avsc.class) != null));

        return Stream.concat(annotated, avscGenerated)
                .distinct()
                .toList();
    }

    private List<TypeElement> computeCurrentAndConsumedEventElements() {
        return Stream.concat(currentCompilationEventElements().stream(), eventElementsFromClasspath())
                .distinct()
                .toList();
    }

    /**
     * Returns event type elements that belong to the currently compiled module only.
     *
     * @return deduplicated stream of local event types
     */
    public Stream<TypeElement> eventElementsFromCurrentCompilation() {
        return eventElements();
    }

    /**
     * Returns the types annotated with {@code @StreamState} that belong to the currently compiled module.
     *
     * @return stream of local state types
     */
    public Stream<TypeElement> streamStateElementsFromCurrentCompilation() {
        return roundEnvironment.getElementsAnnotatedWith(StreamState.class)
                .stream()
                .filter(TypeElement.class::isInstance)
                .map(TypeElement.class::cast)
                .filter(this::isFromCurrentCompilation);
    }

    /**
     * Returns {@code @Avsc}-annotated interfaces that belong to the currently compiled module.
     *
     * @return stream of local {@code @Avsc}-annotated interfaces
     */
    public Stream<TypeElement> avscElementsFromCurrentCompilation() {
        return roundEnvironment.getElementsAnnotatedWith(Avsc.class)
                .stream()
                .map(TypeElement.class::cast)
                .filter(this::isFromCurrentCompilation);
    }

    /**
     * Returns whether the given type belongs to the current compilation unit (not dependency
     * classpath input).
     * <p>
     * Nested types (e.g. a sealed interface declared inside an {@code @Aggregate} record) are
     * considered part of the current compilation when their enclosing top-level type is.
     *
     * @param type
     *         the type to check
     * @return true when the type originates from current compilation rounds
     */
    public boolean isFromCurrentCompilation(TypeElement type) {
        if (currentCompilationTypeNames.contains(type.getQualifiedName().toString())) {
            return true;
        }
        var enclosing = type.getEnclosingElement();
        if (enclosing instanceof TypeElement enclosingType) {
            return isFromCurrentCompilation(enclosingType);
        }
        return false;
    }

    private Stream<TypeElement> eventElementsFromClasspath() {
        return roundEnvironment.getElementsAnnotatedWith(EventHandler.class)
                .stream()
                .filter(e -> e.getKind() == ElementKind.METHOD)
                .map(ExecutableElement.class::cast)
                .flatMap(method -> method.getParameters().stream())
                .map(VariableElement::asType)
                .filter(type -> type.getKind().name().equals("DECLARED"))
                .map(type -> (TypeElement) ((DeclaredType) type).asElement())
                .filter(type -> type.getAnnotationsByType(Event.class).length > 0);
    }

    /**
     * Returns the plugin override registry for an aggregate class.
     *
     * <p>Reads and validates any {@code @Generate} annotations on the class, building a registry
     * of overrides. Results are cached for the lifetime of this context.
     *
     * @param aggregateType
     *         the aggregate type element
     * @return a registry of plugin overrides (empty if none are defined)
     */
    @PrefabInternal
    public PluginOverrideRegistry pluginOverridesFor(TypeElement aggregateType) {
        String typeName = aggregateType.getQualifiedName().toString();
        return pluginOverridesByType.computeIfAbsent(
                typeName,
                k -> generateAnnotationValidator.validateAndBuildRegistry(aggregateType)
        );
    }

    /**
     * Check whether a plugin is enabled for an aggregate.
     *
     * <p>Queries the plugin override registry for the given type element.
     *
     * @param aggregateType
     *         the aggregate type element
     * @param pluginClass
     *         the plugin class to check
     * @return true if the plugin should be enabled
     */
    @PrefabInternal
    public boolean isPluginEnabledFor(TypeElement aggregateType, Class<?> pluginClass) {
        Optional<PluginOverride> override = pluginOverridesFor(aggregateType).getOverride(pluginClass);
        return override.map(PluginOverride::isEnabled).orElseGet(() -> configuration.isPluginEnabled(pluginClass));
    }

    /**
     * Get the output target for a plugin on an aggregate.
     *
     * <p>Queries the plugin override registry for the given type element.
     *
     * @param aggregateType
     *         the aggregate type element
     * @param pluginClass
     *         the plugin class to check
     * @return the output target (never null)
     */
    @PrefabInternal
    public OutputTarget getOutputTargetFor(TypeElement aggregateType, Class<?> pluginClass) {
        return pluginOverridesFor(aggregateType).getOutputTarget(pluginClass);
    }

    /**
     * Returns processor-wide plugin configuration resolved from compiler options.
     */
    @PrefabInternal
    public PrefabConfiguration configuration() {
        return configuration;
    }

    /**
     * Runs plugin generation code in a scope that exposes the plugin's resolved output target.
     */
    @PrefabInternal
    public void withPluginOutputTarget(TypeElement aggregateType, Class<?> pluginClass, Runnable action) {
        withOutputTarget(getOutputTargetFor(aggregateType, pluginClass), action);
    }

    /**
     * Runs plugin generation code in a scope that exposes the plugin's resolved output target.
     */
    @PrefabInternal
    public <T> T withPluginOutputTarget(TypeElement aggregateType, Class<?> pluginClass, Supplier<T> action) {
        return withOutputTarget(getOutputTargetFor(aggregateType, pluginClass), action);
    }

    /**
     * Runs generation code in an explicit output-target scope.
     */
    @PrefabInternal
    public void withOutputTarget(OutputTarget target, Runnable action) {
        PluginOutputScope.run(this, target, action);
    }

    /**
     * Runs generation code in an explicit output-target scope.
     */
    @PrefabInternal
    public <T> T withOutputTarget(OutputTarget target, Supplier<T> action) {
        return PluginOutputScope.call(this, target, action);
    }

    /**
     * Logs an error message associated with a specific element.
     *
     * @param message
     *         the error message
     * @param element
     *         the element associated with the error
     */
    public void logError(String message, Element element) {
        processingEnvironment.getMessager().printMessage(Diagnostic.Kind.ERROR, message, element);
    }

    /**
     * Returns the configured builder setter-method prefix.
     *
     * <p>Read from the {@code prefab.builder.setterPrefix} annotation-processor option
     * (pass via {@code -Aprefab.builder.setterPrefix=} on the compiler command line or via the
     * Maven {@code compilerArg} / Gradle {@code compilerArgs} build configuration).
     * Defaults to {@code ""} when the option is absent.
     * An empty string produces prefix-less setter names equal to the field name.
     *
     * @return the builder setter prefix, never {@code null}
     */
    @PrefabInternal
    public String builderSetterPrefix() {
        return processingEnvironment.getOptions().getOrDefault("prefab.builder.setterPrefix", "");
    }

    /**
     * Returns the application-wide default language of full-text filters, used in the generated PostgreSQL index of
     * filters without a language.
     *
     * <p>Read from the {@code prefab.fullText.language} annotation-processor option and defaults to {@code simple}.
     * The processor records it in {@code META-INF/prefab/full-text.properties}, which makes it the default language of
     * the queries too, so the Spring property {@code prefab.full-text.language} is only an optional override.
     *
     * @return the default full-text language, never {@code null}
     */
    @PrefabInternal
    public String fullTextLanguage() {
        var language = processingEnvironment.getOptions().get(FullTextLanguages.OPTION);
        return language == null || language.isBlank() ? FullTextLanguages.NEUTRAL : language.trim();
    }

    /**
     * Logs a note message associated with a specific element.
     *
     * @param message
     *         the note message
     * @param element
     *         the element associated with the note
     */
    public void logNote(String message, Element element) {
        processingEnvironment.getMessager().printMessage(Diagnostic.Kind.NOTE, message, element);
    }

    private static boolean isOnClasspath(ProcessingEnvironment environment, Class<?> type) {
        return environment.getElementUtils().getTypeElement(type.getCanonicalName()) != null;
    }
}
