package be.appify.prefab.processor;

import be.appify.prefab.core.api.PrefabInternal;
import be.appify.prefab.processor.format.EventFormats;
import be.appify.prefab.processor.format.StreamStateFormats;
import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.AsyncCommit;
import be.appify.prefab.core.annotations.ByReference;
import be.appify.prefab.core.annotations.EventHandler;
import be.appify.prefab.core.annotations.EventSnapshot;
import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.core.annotations.Computed;
import be.appify.prefab.core.annotations.Multicast;
import be.appify.prefab.core.annotations.OutputTarget;
import be.appify.prefab.core.annotations.operation.Autocomplete;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.Download;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Security;
import be.appify.prefab.core.annotations.operation.Streaming;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.util.FullTextLanguages;
import be.appify.prefab.processor.error.ErrorReporter;
import be.appify.prefab.processor.handwritten.HandWrittenFindings;
import be.appify.prefab.processor.error.ProcessingGuard;
import be.appify.prefab.processor.event.EventBindings;
import be.appify.prefab.processor.frontend.FrontendValidator;
import be.appify.prefab.processor.frontend.Frontends;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.ServiceKeyValidator;
import be.appify.prefab.processor.operation.CreateOrUpdateValidator;
import be.appify.prefab.processor.rest.RestEndpointValidator;
import be.appify.prefab.processor.rest.getlist.FullTextFields;
import com.google.auto.service.AutoService;
import java.lang.annotation.Annotation;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.Spliterators;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.Processor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.annotation.processing.SupportedOptions;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.tools.Diagnostic;

/**
 * Annotation processor for Prefab framework that generates code based on annotated aggregates.
 */
@SupportedAnnotationTypes({
        "be.appify.prefab.core.annotations.*",
        "be.appify.prefab.core.annotations.operation.*",
})
@SupportedOptions({"prefab.builder.setterPrefix", FullTextLanguages.OPTION, "prefab.events.baselineDir",
        "prefab.events.compatibility", EventFormats.OPTION, ErrorReporter.STACKTRACE_OPTION,
        HandWrittenFindings.SEVERITY_OPTION, PrefabConfiguration.OBSERVATIONS_ENABLED_OPTION,
        InheritedConstraints.OPTION, BuildLayout.TEST_SOURCES_OPTION, ProcessorTimings.OPTION})
@PrefabInternal
@AutoService(Processor.class)
@SuppressWarnings("unused")
public class PrefabProcessor extends AbstractProcessor {

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public synchronized void init(ProcessingEnvironment environment) {
        super.init(environment);
        timings = ProcessorTimings.of(environment.getOptions());
    }

    @Override
    public Set<String> getSupportedOptions() {
        // The default policy of the frontends Prefab ships; a third-party frontend's option is not known up front,
        // and loading plugins here would break modules that compile with this processor on their processor path.
        var options = new LinkedHashSet<>(super.getSupportedOptions());
        Stream.of(Frontend.REST, Frontend.MCP, Frontend.GRAPHQL, Frontend.THYMELEAF)
                .map(Frontends::optionName)
                .forEach(options::add);
        return options;
    }

    // Aggregates whose field types were unresolved in a previous round.
    // AbstractProcessor is instantiated once per compilation, so instance state persists across rounds.
    private final Set<TypeElement> deferredAggregates = new LinkedHashSet<>();
    private final Set<TypeElement> deferredPolymorphicAggregates = new LinkedHashSet<>();
    private final Set<ExecutableElement> deferredEventHandlers = new LinkedHashSet<>();

    // Off unless -Aprefab.timings.enabled=true; set in init, once the options are known.
    private ProcessorTimings timings = ProcessorTimings.OFF;

    // All aggregate manifests resolved across all rounds, used for global file generation.
    private final List<AggregateManifest> allResolvedAggregates = new ArrayList<>();
    private final List<PolymorphicAggregateManifest> allResolvedPolymorphicAggregates = new ArrayList<>();
    private boolean globalFilesWritten = false;
    private boolean eventFilesWritten = false;
    private boolean frontendOptionsValidated = false;
    private final ViewWriter viewWriter = new ViewWriter();
    private final GeneratedCodeMarker generatedCodeMarker = new GeneratedCodeMarker();
    private final FullTextLanguageMarker fullTextLanguageMarker = new FullTextLanguageMarker();

    // Plugin list is stable for the lifetime of the processor; detect once and reuse across rounds.
    private List<PrefabPlugin> cachedPlugins;

    /** Creates a processor that discovers its plugins with {@link ServiceLoader}. */
    public PrefabProcessor() {
    }

    /**
     * Creates a processor with an explicit set of plugins instead of {@link ServiceLoader} discovery.
     *
     * @param plugins the plugins to run; they are executed in {@link PrefabPlugin#EXECUTION_ORDER}
     */
    PrefabProcessor(List<PrefabPlugin> plugins) {
        cachedPlugins = sorted(plugins.stream());
    }

    // Tracking sets for deduplication across rounds (source elements are visible in every round).
    private final Set<String> processedAggregateNames = new LinkedHashSet<>();
    private final Set<String> failedAggregateNames = new LinkedHashSet<>();
    private final Set<String> processedPolymorphicAggregateNames = new LinkedHashSet<>();
    private final Set<String> processedAdditionalFilesAggregates = new LinkedHashSet<>();
    private final Set<String> processedFrontendAggregates = new LinkedHashSet<>();
    private final Set<String> processedAdditionalFilesPolymorphicAggregates = new LinkedHashSet<>();
    private final Set<String> seenEventElementNames = new LinkedHashSet<>();
    private final Set<String> seenStateElementNames = new LinkedHashSet<>();
    private final Set<String> currentCompilationTypeNames = new LinkedHashSet<>();
    private final IncrementalBuildState incrementalState = new IncrementalBuildState();

    // Plugins whose initContext failed; calling them again would only produce consequent errors.
    private final Set<PrefabPlugin> failedPlugins = new LinkedHashSet<>();

    private static final String PROCESSOR_COMPONENT = "the Prefab annotation processor";

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment environment) {
        var guard = new ProcessingGuard(new ErrorReporter(processingEnv));
        timings.round(() -> {
            guard.run("the Prefab generated-code marker", null,
                    () -> generatedCodeMarker.writeOnce(processingEnv.getFiler()));
            guard.run(PROCESSOR_COMPONENT, null, () -> processRound(environment));
        });
        if (environment.processingOver()) {
            timings.report().ifPresent(report -> processingEnv.getMessager().printMessage(Diagnostic.Kind.NOTE, report));
        }
        return true;
    }

    private void processRound(RoundEnvironment environment) {
        var plugins = detectPlugins();
        var context = timings.phase("setup", () -> {
            clearRoundCaches();
            rememberCurrentCompilationTypeNames(environment);
            return new PrefabContext(
                    processingEnv,
                    plugins,
                    environment,
                    deferredEventHandlers,
                    currentCompilationTypeNames,
                    incrementalState);
        });
        timings.phase("incremental state", () -> incrementalState.observe(context));
        if (!timings.phase("validation", () -> inputsAreValid(context, environment))) {
            return;
        }
        plugins.forEach(plugin -> {
            if (!runPlugin(context, plugin, hook("initContext", p -> p.initContext(context)))) {
                failedPlugins.add(plugin);
            }
        });
        if (hasAvscAnnotations(context) && !eventFilesWritten) {
            eventFilesWritten = true;
            timings.phase("event files", () -> plugins.stream()
                    .filter(plugin -> context.configuration().isPluginEnabled(plugin.getClass()))
                    .forEach(plugin -> runPlugin(context, plugin, hook("writeEventFiles", PrefabPlugin::writeEventFiles))));
        }
        var aggregates = timings.phase("manifests", () -> resolveAggregates(context, environment));
        var polymorphicAggregates = timings.phase("manifests",
                () -> resolvePolymorphicAggregates(context, environment));
        timings.phase("validation", () -> validateModel(context, environment));
        var writtenAggregates = timings.phase("aggregate writers", () -> writeAggregates(context, aggregates));
        var writtenPolymorphicAggregates = timings.phase("aggregate writers",
                () -> writePolymorphicAggregates(context, polymorphicAggregates));
        timings.phase("views", () -> context.guard().run(PROCESSOR_COMPONENT, null,
                () -> viewWriter.writeViews(context, environment)));
        timings.phase("additional files",
                () -> writeAdditionalFilesIfNeeded(context, plugins, writtenAggregates, writtenPolymorphicAggregates));
        timings.phase("frontends", () -> writeFrontends(context, writtenAggregates, writtenPolymorphicAggregates));
        allResolvedAggregates.addAll(writtenAggregates);
        allResolvedPolymorphicAggregates.addAll(writtenPolymorphicAggregates);
        if (!globalFilesWritten && deferredAggregates.isEmpty() && deferredPolymorphicAggregates.isEmpty()) {
            globalFilesWritten = true;
            timings.phase("global files", () -> {
                writeGlobalFiles(context, plugins);
                writeFullTextLanguage(context);
            });
        }
        deferredEventHandlers.clear();
        deferredEventHandlers.addAll(context.newlyDeferredEventHandlers());
        if (environment.processingOver() && !environment.errorRaised()) {
            finishProcessing(context, plugins);
        }
    }

    private void finishProcessing(PrefabContext context, List<PrefabPlugin> plugins) {
        var finished = timings.phase("finish", () -> {
            var allFinished = true;
            for (var plugin : plugins) {
                // A globally disabled plugin may still have been enabled on a single aggregate.
                if (!runPlugin(context, plugin, hook("finishProcessing", PrefabPlugin::finishProcessing))) {
                    allFinished = false;
                }
            }
            return allFinished;
        });
        if (finished && failedAggregateNames.isEmpty()) {
            timings.phase("incremental state", incrementalState::finish);
        }
    }

    /** Validations of the model that run after the aggregate manifests are resolved. */
    private void validateModel(PrefabContext context, RoundEnvironment environment) {
        // Validate @Generate annotations eagerly to emit compile errors early
        validateGenerateAnnotationsEagerly(context, environment);
        validateComputedMethods(environment);
        new OmittedFields(processingEnv).validate(environment);
        validateSecurityAnnotations(environment);
        validateFrontends(context, environment);
        validateNoTypeLevelCreateOnAggregates(environment);
    }

    private boolean inputsAreValid(PrefabContext context, RoundEnvironment environment) {
        var validEvents = context.eventElementsFromCurrentCompilation()
                .map(element -> EventBindings.validate(element, context))
                .toList().stream().allMatch(Boolean::booleanValue);
        var validHandlers = environment.getElementsAnnotatedWith(EventHandler.class).stream()
                .filter(ExecutableElement.class::isInstance)
                .map(ExecutableElement.class::cast)
                .map(handler -> validateEventHandlerFactory(handler, context)
                        && EventBindings.validateHandler(handler, context))
                .toList().stream().allMatch(Boolean::booleanValue);
        var validState = context.streamStateElementsFromCurrentCompilation()
                .map(element -> StreamStateFormats.validate(element, context))
                .toList().stream().allMatch(Boolean::booleanValue);
        var validServiceKeys = ServiceKeyValidator.validate(environment, processingEnv);
        var validCreateOrUpdateBindings = CreateOrUpdateValidator.validate(environment, processingEnv);
        var validRestEndpoints = RestEndpointValidator.validate(environment, processingEnv.getMessager());
        return validEvents && validHandlers && validState && validServiceKeys && validCreateOrUpdateBindings
                && validRestEndpoints;
    }

    private boolean validateEventHandlerFactory(ExecutableElement handler, PrefabContext context) {
        if (handler.getModifiers().contains(Modifier.STATIC)
                || handler.getAnnotation(ByReference.class) != null
                || handler.getAnnotation(Multicast.class) != null
                || handler.getEnclosingElement().getAnnotation(Aggregate.class) == null) {
            return true;
        }
        context.logError(
                ("[@EventHandler] %s: an event-driven factory on aggregate %s must be static. "
                        + "Suggested fix: add 'static' to %s to create a new aggregate from the event; "
                        + "to update existing aggregates, use @ByReference or @Multicast on the instance handler.")
                        .formatted(handler.getSimpleName(), handler.getEnclosingElement().getSimpleName(),
                                handler.getSimpleName()),
                handler);
        return false;
    }

    private void validateFrontends(PrefabContext context, RoundEnvironment environment) {
        var frontends = context.frontends();
        FrontendValidator.validate(environment, frontends, processingEnv.getMessager());
        if (!frontendOptionsValidated) {
            frontendOptionsValidated = true;
            FrontendValidator.validateOptions(frontends, processingEnv.getMessager());
        }
    }

    /**
     * Hands every frontend the operations it exposes, once per aggregate and view. Each frontend generates its adapters
     * from the operation model and the generated application layer; it never sees another frontend's operations.
     */
    private void writeFrontends(
            PrefabContext context,
            List<AggregateManifest> aggregates,
            List<PolymorphicAggregateManifest> polymorphicAggregates
    ) {
        var frontends = context.frontends();
        var enabled = frontends.plugins().stream()
                .filter(plugin -> context.configuration().isPluginEnabled(plugin.getClass()))
                .toList();
        var views = viewWriter.drainWritten();
        if (enabled.isEmpty()) {
            return;
        }
        var operations = Stream.concat(
                aggregates.stream()
                        .filter(manifest -> processedFrontendAggregates.add(manifest.qualifiedName()))
                        .flatMap(manifest -> guarded(context, (TypeElement) manifest.element(),
                                () -> AggregateOperations.of(manifest))),
                polymorphicAggregates.stream()
                        .filter(manifest -> processedFrontendAggregates.add(
                                manifest.packageName() + "." + manifest.simpleName()))
                        .flatMap(manifest -> guarded(context, (TypeElement) manifest.type().asElement(),
                                () -> AggregateOperations.of(manifest)))).toList();
        enabled.forEach(plugin -> {
            operations.forEach(aggregate -> {
                var exposed = frontends.exposedBy(plugin, aggregate);
                if (!exposed.isEmpty() && context.isPluginEnabledFor((TypeElement) aggregate.source(), plugin.getClass())) {
                    timings.aggregate(((TypeElement) aggregate.source()).getQualifiedName().toString(), () ->
                            runPlugin(context, plugin, hook("writeFrontend", ignored -> {
                                plugin.writeFrontend(aggregate, exposed);
                                plugin.writeTestSupport(aggregate, exposed);
                            })));
                }
            });
            views.forEach(view -> {
                var exposed = frontends.exposedBy(plugin, view);
                if (!exposed.isEmpty() && context.isPluginEnabledFor((TypeElement) view.source(), plugin.getClass())) {
                    runPlugin(context, plugin, hook("writeFrontend", ignored -> plugin.writeFrontend(view, exposed)));
                }
            });
        });
    }

    private boolean runPlugin(PrefabContext context, PrefabPlugin plugin, PluginHook hook) {
        return !failedPlugins.contains(plugin)
                && context.guard().run("plugin " + plugin.getClass().getName(), null,
                () -> timings.plugin(plugin.getClass(), hook.name(), () -> hook.action().accept(plugin)));
    }

    private static PluginHook hook(String name, Consumer<PrefabPlugin> action) {
        return new PluginHook(name, action);
    }

    /** A call of a plugin, named for the timings report. */
    private record PluginHook(String name, Consumer<PrefabPlugin> action) {
    }

    private void clearRoundCaches() {
        // Only evict ERROR-kind (unresolved) type mirrors; stable, fully-resolved types survive across rounds.
        // Class-keyed and TypeElement-keyed caches never need eviction because those keys are stable.
        TypeManifest.clearUnresolvedTypeCache();
    }

    private void rememberCurrentCompilationTypeNames(RoundEnvironment environment) {
        environment.getRootElements().stream()
                .filter(TypeElement.class::isInstance)
                .map(TypeElement.class::cast)
                .map(type -> type.getQualifiedName().toString())
                .forEach(currentCompilationTypeNames::add);
    }

    /**
     * Validate all @Generate annotations on discovered aggregates. This ensures compilation
     * errors are emitted early, before any code generation happens.
     */
    private void validateGenerateAnnotationsEagerly(PrefabContext context, RoundEnvironment environment) {
        environment.getElementsAnnotatedWith(Aggregate.class).stream()
                .filter(e -> e.getKind().isClass())
                .map(TypeElement.class::cast)
                .forEach(context::pluginOverridesFor);
    }

    /**
     * Validate all @Computed methods: they must be public, take no arguments, return a value and not clash with a
     * field of the enclosing type, otherwise the generated response record would not compile or Jackson could not
     * serialize the synthetic field.
     */
    private void validateComputedMethods(RoundEnvironment environment) {
        environment.getElementsAnnotatedWith(Computed.class).stream()
                .filter(ExecutableElement.class::isInstance)
                .map(ExecutableElement.class::cast)
                .forEach(method -> {
                    if (!method.getModifiers().contains(Modifier.PUBLIC)
                            || !method.getParameters().isEmpty()
                            || method.getReturnType().getKind() == TypeKind.VOID) {
                        processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR,
                                "[@Computed] " + method.getSimpleName() + ": method must be public, take no arguments, and return a value.\n"
                                        + "Suggested fix: declare the method as: public <ReturnType> " + method.getSimpleName() + "() { ... }",
                                method);
                    }
                    var clashesWithField = method.getEnclosingElement().getEnclosedElements().stream()
                            .anyMatch(element -> element.getKind() == ElementKind.FIELD
                                    && element.getSimpleName().contentEquals(method.getSimpleName()));
                    if (clashesWithField) {
                        processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR,
                                "[@Computed] " + method.getSimpleName() + ": method name clashes with a field of the same name.\n"
                                        + "Suggested fix: rename either the field or the method to avoid the conflict",
                                method);
                    }
                });
    }

    /**
     * {@code @Create} is allowed on a type only for {@code @ViewOf} create forms. On an aggregate it would compile
     * without generating a create endpoint, so reject it and point at the constructor or factory method instead.
     */
    private void validateNoTypeLevelCreateOnAggregates(RoundEnvironment environment) {
        environment.getElementsAnnotatedWith(Create.class).stream()
                .filter(element -> element.getKind().isClass() || element.getKind() == ElementKind.RECORD)
                .filter(element -> element.getAnnotation(Aggregate.class) != null)
                .forEach(type -> processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR,
                        "[@Create] " + type.getSimpleName() + ": @Create cannot be placed on an @Aggregate type, "
                                + "so no create endpoint would be generated.\n"
                                + "Suggested fix: " + createTargetAdvice(type),
                        type));
    }

    private static String createTargetAdvice(Element type) {
        return type.getAnnotation(AsyncCommit.class) != null
                ? "move @Create to a public static factory method of " + type.getSimpleName()
                + " (an @AsyncCommit aggregate creates through a factory method)"
                : "move @Create to the constructor of " + type.getSimpleName()
                + " that creates the aggregate (for @AsyncCommit aggregates, a public static factory method)";
    }

    private void validateSecurityAnnotations(RoundEnvironment environment) {
        validateSecurityAnnotation(environment, Autocomplete.class, Autocomplete::security);
        validateSecurityAnnotation(environment, Create.class, Create::security);
        validateSecurityAnnotation(environment, Delete.class, Delete::security);
        validateSecurityAnnotation(environment, Download.class, Download::security);
        validateSecurityAnnotation(environment, GetById.class, GetById::security);
        validateSecurityAnnotation(environment, GetList.class, GetList::security);
        validateSecurityAnnotation(environment, Streaming.class, Streaming::security);
        validateSecurityAnnotation(environment, Update.class, Update::security);
    }

    private <A extends Annotation> void validateSecurityAnnotation(
            RoundEnvironment environment,
            Class<A> annotationType,
            Function<A, Security> securityExtractor
    ) {
        environment.getElementsAnnotatedWith(annotationType).forEach(element -> {
            var annotation = element.getAnnotation(annotationType);
            if (annotation != null && !UnresolvedAnnotations.hasUnresolvedAnnotation(element)) {
                validateSecurityConfiguration(element, securityExtractor.apply(annotation));
            }
        });
    }

    private void validateSecurityConfiguration(javax.lang.model.element.Element element, Security security) {
        if (!security.authority().isBlank() && !security.role().isBlank()) {
            processingEnv.getMessager().printMessage(
                    Diagnostic.Kind.ERROR,
                    "[@Security] " + element.getSimpleName() + ": only one of authority or role can be specified, not both.\n"
                            + "Suggested fix: remove either the authority() or role() attribute from @Security",
                    element);
        }
        if (security.publicAccess() && (!security.authority().isBlank() || !security.role().isBlank())) {
            processingEnv.getMessager().printMessage(
                    Diagnostic.Kind.ERROR,
                    "[@Security] " + element.getSimpleName() + ": publicAccess = true cannot be combined with "
                            + "authority or role, because a public endpoint requires neither.\n"
                            + "Suggested fix: remove authority() and role(), or remove publicAccess",
                    element);
        }
        if (!security.enabled() && !security.publicAccess()) {
            processingEnv.getMessager().printMessage(
                    Diagnostic.Kind.WARNING,
                    "[@Security] " + element.getSimpleName() + ": enabled = false removes the authorization rule "
                            + "but does not declare the endpoint public, so the generated security conformance test "
                            + "fails when it is reachable anonymously.\n"
                            + "Suggested fix: replace enabled = false with publicAccess = true if the endpoint is "
                            + "public on purpose, or remove it to require authentication",
                    element);
        }
    }

    private boolean hasAvscAnnotations(PrefabContext context) {
        return context.avscElementsFromCurrentCompilation().findAny().isPresent()
                || !context.roundEnvironment().getElementsAnnotatedWith(EventSnapshot.class).isEmpty();
    }

    private List<AggregateManifest> resolveAggregates(PrefabContext context, RoundEnvironment environment) {
        var aggregateElements = Stream.concat(
                        environment.getElementsAnnotatedWith(Aggregate.class).stream()
                                .filter(e -> e.getKind().isClass() && !e.getModifiers().contains(Modifier.ABSTRACT))
                                .map(TypeElement.class::cast),
                        deferredAggregates.stream())
                .collect(Collectors.toCollection(LinkedHashSet::new));

        var aggregates = aggregateElements.stream()
                .filter(element -> !ClassManifest.hasUnresolvedFields(element))
                .flatMap(element -> guarded(context, element,
                        () -> timings.aggregate(element.getQualifiedName().toString(),
                                () -> AggregateManifest.from(element, processingEnv))))
                .toList();

        deferredAggregates.clear();
        aggregateElements.stream()
                .filter(ClassManifest::hasUnresolvedFields)
                .forEach(deferredAggregates::add);
        return aggregates;
    }

    private List<PolymorphicAggregateManifest> resolvePolymorphicAggregates(
            PrefabContext context,
            RoundEnvironment environment
    ) {
        var polymorphicAggregateElements = Stream.concat(
                        environment.getElementsAnnotatedWith(Aggregate.class).stream()
                                .filter(e -> e.getModifiers().contains(Modifier.SEALED))
                                .map(TypeElement.class::cast),
                        deferredPolymorphicAggregates.stream())
                .collect(Collectors.toCollection(LinkedHashSet::new));

        var polymorphicAggregates = polymorphicAggregateElements.stream()
                .filter(element -> element.getPermittedSubclasses().stream()
                        .filter(s -> s.getKind() == TypeKind.DECLARED)
                        .map(s -> (TypeElement) ((DeclaredType) s).asElement())
                        .noneMatch(ClassManifest::hasUnresolvedFields))
                .flatMap(element -> guarded(context, element,
                        () -> timings.aggregate(element.getQualifiedName().toString(),
                                () -> PolymorphicAggregateManifest.of(element, processingEnv))))
                .toList();

        deferredPolymorphicAggregates.clear();
        polymorphicAggregateElements.stream()
                .filter(element -> element.getPermittedSubclasses().stream()
                        .filter(s -> s.getKind() == TypeKind.DECLARED)
                        .map(s -> (TypeElement) ((DeclaredType) s).asElement())
                        .anyMatch(ClassManifest::hasUnresolvedFields))
                .forEach(deferredPolymorphicAggregates::add);
        return polymorphicAggregates;
    }

    /**
     * Evaluates a supplier behind the failure boundary; a failure is reported and yields an empty stream so that
     * independent aggregates are still processed.
     */
    private <T> Stream<T> guarded(PrefabContext context, TypeElement element, Supplier<T> supplier) {
        var result = new ArrayList<T>(1);
        context.guard().run(PROCESSOR_COMPONENT, element, () -> result.add(supplier.get()));
        return result.stream();
    }

    private List<AggregateManifest> writeAggregates(PrefabContext context, List<AggregateManifest> aggregates) {
        var written = new ArrayList<AggregateManifest>();
        aggregates.forEach(manifest -> {
            if (!processedAggregateNames.add(manifest.qualifiedName())) {
                // Already handled in an earlier round: only keep it unless that attempt failed.
                if (!failedAggregateNames.contains(manifest.qualifiedName())) {
                    written.add(manifest);
                }
                return;
            }
            var succeeded = context.guard().run(PROCESSOR_COMPONENT, manifest.type().asElement(),
                    () -> timings.aggregate(manifest.qualifiedName(),
                            () -> GeneratedFiles.buffered(processingEnv, timings, () -> {
                                new ApplicationWriter(context).writeApplicationLayer(manifest);
                                new PersistenceWriter(context).writePersistenceLayer(manifest);
                            })));
            if (succeeded) {
                written.add(manifest);
            } else {
                failedAggregateNames.add(manifest.qualifiedName());
            }
        });
        return written;
    }

    private List<PolymorphicAggregateManifest> writePolymorphicAggregates(
            PrefabContext context,
            List<PolymorphicAggregateManifest> polymorphicAggregates
    ) {
        var written = new ArrayList<PolymorphicAggregateManifest>();
        polymorphicAggregates.forEach(manifest -> {
            var name = manifest.packageName() + "." + manifest.simpleName();
            if (!processedPolymorphicAggregateNames.add(name)) {
                if (!failedAggregateNames.contains(name)) {
                    written.add(manifest);
                }
                return;
            }
            var succeeded = context.guard().run(PROCESSOR_COMPONENT, manifest.type().asElement(),
                    () -> timings.aggregate(name,
                            () -> GeneratedFiles.buffered(processingEnv, timings, () -> {
                                new PersistenceWriter(context).writePolymorphicPersistenceLayer(manifest);
                                new PolymorphicJdbcConverterWriter(context).writeConverters(manifest);
                                new ApplicationWriter(context).writePolymorphicApplicationLayer(manifest);
                            })));
            if (succeeded) {
                written.add(manifest);
            } else {
                failedAggregateNames.add(name);
            }
        });
        return written;
    }

    private void writeAdditionalFilesIfNeeded(
            PrefabContext context,
            List<PrefabPlugin> plugins,
            List<AggregateManifest> aggregates,
            List<PolymorphicAggregateManifest> polymorphicAggregates) {
        var newAggregates = aggregates.stream()
                .filter(m -> !processedAdditionalFilesAggregates.contains(m.qualifiedName()))
                .toList();
        var newPolymorphicAggregates = polymorphicAggregates.stream()
                .filter(m -> !processedAdditionalFilesPolymorphicAggregates.contains(
                        m.packageName() + "." + m.simpleName()))
                .toList();
        var eventScope = plugins.stream()
                .map(PrefabPlugin::additionalFileEventScope)
                .max(Enum::compareTo)
                .orElse(PrefabContext.EventScope.CURRENT_COMPILATION);
        var currentEventElementNames = context.eventElements(eventScope)
                .map(e -> e.getQualifiedName().toString())
                .collect(Collectors.toSet());
        var hasNewEventElements = !seenEventElementNames.containsAll(currentEventElementNames);
        var currentStateElementNames = context.streamStateElementsFromCurrentCompilation()
                .map(e -> e.getQualifiedName().toString())
                .collect(Collectors.toSet());
        var hasNewStateElements = !seenStateElementNames.containsAll(currentStateElementNames);
        if (newAggregates.isEmpty() && newPolymorphicAggregates.isEmpty()
                && !hasNewEventElements && !hasNewStateElements) {
            return;
        }
        plugins.forEach(plugin -> writeAdditionalFilesForPlugin(context, plugin, newAggregates, newPolymorphicAggregates));
        newAggregates.stream().map(ClassManifest::qualifiedName).forEach(processedAdditionalFilesAggregates::add);
        newPolymorphicAggregates.stream()
                .map(m -> m.packageName() + "." + m.simpleName())
                .forEach(processedAdditionalFilesPolymorphicAggregates::add);
        seenEventElementNames.addAll(currentEventElementNames);
        seenStateElementNames.addAll(currentStateElementNames);
    }

    private void writeFullTextLanguage(PrefabContext context) {
        if (allResolvedAggregates.stream().anyMatch(manifest -> !FullTextFields.weightsOf(manifest).isEmpty())) {
            context.guard().run(PROCESSOR_COMPONENT, null,
                    () -> fullTextLanguageMarker.writeOnce(processingEnv.getFiler(), context.fullTextLanguage()));
        }
    }

    private void writeGlobalFiles(PrefabContext context, List<PrefabPlugin> plugins) {
        plugins.forEach(plugin -> {
                    var globallyEnabled = context.configuration().isPluginEnabled(plugin.getClass());
                    var defaultAggregates = allResolvedAggregates.stream()
                            .filter(manifest -> context.isPluginEnabledFor(manifest.type().asElement(), plugin.getClass()))
                            .filter(manifest -> context.getOutputTargetFor(manifest.type().asElement(), plugin.getClass()) == OutputTarget.DEFAULT)
                            .toList();
                    var mainAggregates = allResolvedAggregates.stream()
                            .filter(manifest -> context.isPluginEnabledFor(manifest.type().asElement(), plugin.getClass()))
                            .filter(manifest -> context.getOutputTargetFor(manifest.type().asElement(), plugin.getClass()) == OutputTarget.MAIN)
                            .toList();
                    var testAggregates = allResolvedAggregates.stream()
                            .filter(manifest -> context.isPluginEnabledFor(manifest.type().asElement(), plugin.getClass()))
                            .filter(manifest -> context.getOutputTargetFor(manifest.type().asElement(), plugin.getClass()) == OutputTarget.TEST)
                            .toList();
                    var defaultPolymorphic = allResolvedPolymorphicAggregates.stream()
                            .filter(manifest -> context.isPluginEnabledFor(manifest.type().asElement(), plugin.getClass()))
                            .filter(manifest -> context.getOutputTargetFor(manifest.type().asElement(), plugin.getClass()) == OutputTarget.DEFAULT)
                            .toList();
                    var mainPolymorphic = allResolvedPolymorphicAggregates.stream()
                            .filter(manifest -> context.isPluginEnabledFor(manifest.type().asElement(), plugin.getClass()))
                            .filter(manifest -> context.getOutputTargetFor(manifest.type().asElement(), plugin.getClass()) == OutputTarget.MAIN)
                            .toList();
                    var testPolymorphic = allResolvedPolymorphicAggregates.stream()
                            .filter(manifest -> context.isPluginEnabledFor(manifest.type().asElement(), plugin.getClass()))
                            .filter(manifest -> context.getOutputTargetFor(manifest.type().asElement(), plugin.getClass()) == OutputTarget.TEST)
                            .toList();
                    if (!globallyEnabled && defaultAggregates.isEmpty() && mainAggregates.isEmpty() && testAggregates.isEmpty()
                            && defaultPolymorphic.isEmpty() && mainPolymorphic.isEmpty() && testPolymorphic.isEmpty()) {
                        return;
                    }
                    if (defaultAggregates.isEmpty() && mainAggregates.isEmpty() && testAggregates.isEmpty()
                            && defaultPolymorphic.isEmpty() && mainPolymorphic.isEmpty() && testPolymorphic.isEmpty()) {
                        runPlugin(context, plugin, hook("writeGlobalFiles", p -> p.writeGlobalFiles(List.of(), List.of())));
                        return;
                    }
                    if (!defaultAggregates.isEmpty() || !defaultPolymorphic.isEmpty()) {
                        runPlugin(context, plugin, hook("writeGlobalFiles", p -> p.writeGlobalFiles(defaultAggregates, defaultPolymorphic)));
                    }
                    if (!mainAggregates.isEmpty() || !mainPolymorphic.isEmpty()) {
                        context.withOutputTarget(OutputTarget.MAIN,
                                () -> runPlugin(context, plugin, hook("writeGlobalFiles", p -> p.writeGlobalFiles(mainAggregates, mainPolymorphic))));
                    }
                    if (!testAggregates.isEmpty() || !testPolymorphic.isEmpty()) {
                        context.withOutputTarget(OutputTarget.TEST,
                                () -> runPlugin(context, plugin, hook("writeGlobalFiles", p -> p.writeGlobalFiles(testAggregates, testPolymorphic))));
                    }
                });
    }

    private void writeAdditionalFilesForPlugin(
            PrefabContext context,
            PrefabPlugin plugin,
            List<AggregateManifest> aggregates,
            List<PolymorphicAggregateManifest> polymorphicAggregates) {
        var globallyEnabled = context.configuration().isPluginEnabled(plugin.getClass());
        var defaultAggregates = aggregates.stream()
                .filter(manifest -> context.isPluginEnabledFor(manifest.type().asElement(), plugin.getClass()))
                .filter(manifest -> context.getOutputTargetFor(manifest.type().asElement(), plugin.getClass()) == OutputTarget.DEFAULT)
                .toList();
        var mainAggregates = aggregates.stream()
                .filter(manifest -> context.isPluginEnabledFor(manifest.type().asElement(), plugin.getClass()))
                .filter(manifest -> context.getOutputTargetFor(manifest.type().asElement(), plugin.getClass()) == OutputTarget.MAIN)
                .toList();
        var testAggregates = aggregates.stream()
                .filter(manifest -> context.isPluginEnabledFor(manifest.type().asElement(), plugin.getClass()))
                .filter(manifest -> context.getOutputTargetFor(manifest.type().asElement(), plugin.getClass()) == OutputTarget.TEST)
                .toList();
        var defaultPolymorphic = polymorphicAggregates.stream()
                .filter(manifest -> context.isPluginEnabledFor(manifest.type().asElement(), plugin.getClass()))
                .filter(manifest -> context.getOutputTargetFor(manifest.type().asElement(), plugin.getClass()) == OutputTarget.DEFAULT)
                .toList();
        var mainPolymorphic = polymorphicAggregates.stream()
                .filter(manifest -> context.isPluginEnabledFor(manifest.type().asElement(), plugin.getClass()))
                .filter(manifest -> context.getOutputTargetFor(manifest.type().asElement(), plugin.getClass()) == OutputTarget.MAIN)
                .toList();
        var testPolymorphic = polymorphicAggregates.stream()
                .filter(manifest -> context.isPluginEnabledFor(manifest.type().asElement(), plugin.getClass()))
                .filter(manifest -> context.getOutputTargetFor(manifest.type().asElement(), plugin.getClass()) == OutputTarget.TEST)
                .toList();
        if (!globallyEnabled && defaultAggregates.isEmpty() && mainAggregates.isEmpty() && testAggregates.isEmpty()
                && defaultPolymorphic.isEmpty() && mainPolymorphic.isEmpty() && testPolymorphic.isEmpty()) {
            return;
        }
        if (defaultAggregates.isEmpty() && mainAggregates.isEmpty() && testAggregates.isEmpty()
                && defaultPolymorphic.isEmpty() && mainPolymorphic.isEmpty() && testPolymorphic.isEmpty()) {
            runPlugin(context, plugin, hook("writeAdditionalFiles", p -> p.writeAdditionalFiles(List.of(), List.of())));
            return;
        }
        if (!defaultAggregates.isEmpty() || !defaultPolymorphic.isEmpty()) {
            runPlugin(context, plugin, hook("writeAdditionalFiles", p -> p.writeAdditionalFiles(defaultAggregates, defaultPolymorphic)));
        }
        if (!mainAggregates.isEmpty() || !mainPolymorphic.isEmpty()) {
            context.withOutputTarget(OutputTarget.MAIN,
                    () -> runPlugin(context, plugin, hook("writeAdditionalFiles", p -> p.writeAdditionalFiles(mainAggregates, mainPolymorphic))));
        }
        if (!testAggregates.isEmpty() || !testPolymorphic.isEmpty()) {
            context.withOutputTarget(OutputTarget.TEST,
                    () -> runPlugin(context, plugin, hook("writeAdditionalFiles", p -> p.writeAdditionalFiles(testAggregates, testPolymorphic))));
        }
    }

    private List<PrefabPlugin> detectPlugins() {
        if (cachedPlugins == null) {
            var loader = ServiceLoader.load(PrefabPlugin.class, getClass().getClassLoader()).iterator();
            cachedPlugins = sorted(StreamSupport.stream(Spliterators.spliteratorUnknownSize(loader, 0), false));
        }
        return cachedPlugins;
    }

    private static List<PrefabPlugin> sorted(Stream<PrefabPlugin> plugins) {
        return plugins.sorted(PrefabPlugin.EXECUTION_ORDER).toList();
    }
}
