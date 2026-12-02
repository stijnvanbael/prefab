package be.appify.prefab.processor.rest.create;

import be.appify.prefab.core.annotations.AsyncCommit;
import be.appify.prefab.core.annotations.OutputTarget;
import be.appify.prefab.core.annotations.rest.Create;
import be.appify.prefab.core.annotations.rest.Update;
import javax.lang.model.type.TypeKind;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.FileOutput;
import be.appify.prefab.processor.OutputTargetFileOutput;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.rest.RestOperationPlugin;
import be.appify.prefab.processor.rest.ExposureResolver;
import be.appify.prefab.processor.observation.ObservationCodeWriter;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.TypeName;
import com.palantir.javapoet.TypeSpec;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;

/**
 * Plugin that handles the @Create annotation to generate controller methods, service methods, request records, and test client methods for
 * creating new instances of a class.
 */
public class CreatePlugin extends RestOperationPlugin {
    private static final Pattern LEADING_PATH_VAR = Pattern.compile("^/\\{(\\w+)}(.*)$");

    private final CreateControllerWriter controllerWriter = new CreateControllerWriter();
    private final AsyncCreateControllerWriter asyncControllerWriter = new AsyncCreateControllerWriter();
    private final CreateServiceWriter serviceWriter = new CreateServiceWriter();
    private final AsyncCreateServiceWriter asyncServiceWriter = new AsyncCreateServiceWriter();
    private final CreateRequestRecordWriter requestRecordWriter = new CreateRequestRecordWriter();
    private final CreateTestClientWriter testClientWriter = new CreateTestClientWriter();
    private final Map<AggregateManifest, Optional<ExecutableElement>> createConstructorsCache =
            Collections.synchronizedMap(new WeakHashMap<>());
    private final Map<AggregateManifest, List<ExecutableElement>> asyncCreateFactoriesCache =
            Collections.synchronizedMap(new WeakHashMap<>());

    @Override
    public void writeController(AggregateManifest manifest, TypeSpec.Builder builder) {
        var asyncFactories = asyncCreateFactoriesOf(manifest);
        asyncFactories.stream()
                .filter(factory -> ExposureResolver.isExposed(context(), (TypeElement) manifest.element(),
                        factory.getAnnotation(Create.class).exposure(),
                        factory.getAnnotation(Create.class).frontends()))
                .forEach(factory -> builder.addMethod(asyncControllerWriter.createMethod(manifest, factory, context())));
        if (asyncFactories.isEmpty()) {
            createConstructorOf(manifest).ifPresent(createConstructor ->
                    {
                        if (ExposureResolver.isExposed(context(), (TypeElement) manifest.element(),
                                createConstructor.getAnnotation(Create.class).exposure(),
                                createConstructor.getAnnotation(Create.class).frontends())) {
                            builder.addMethod(controllerWriter.createMethod(manifest, createConstructor, context()));
                        }
                    });
        }
    }

    @Override
    public void writeService(AggregateManifest manifest, TypeSpec.Builder builder) {
        var asyncFactories = asyncCreateFactoriesOf(manifest);
        asyncFactories.forEach(factory ->
                builder.addMethod(ObservationCodeWriter.serviceMethod(context(),
                        asyncServiceWriter.createMethod(manifest, factory, context()), manifest.simpleName())));
        if (asyncFactories.isEmpty()) {
            createConstructorOf(manifest).ifPresent(createConstructor ->
                    builder.addMethod(ObservationCodeWriter.serviceMethod(context(),
                            serviceWriter.createMethod(manifest, createConstructor, context()), manifest.simpleName())));
        }
    }

    @Override
    public void writeTestClient(AggregateManifest manifest, TypeSpec.Builder builder) {
        var asyncFactories = asyncCreateFactoriesOf(manifest);
        asyncFactories.stream()
                .filter(factory -> ExposureResolver.isExposed(context(), (TypeElement) manifest.element(),
                        factory.getAnnotation(Create.class).exposure(),
                        factory.getAnnotation(Create.class).frontends()))
                .forEach(factory -> testClientWriter.asyncCreateMethods(manifest, factory, context())
                        .forEach(builder::addMethod));
        if (asyncFactories.isEmpty()) {
            createConstructorOf(manifest).ifPresent(createConstructor ->
                    {
                        if (ExposureResolver.isExposed(context(), (TypeElement) manifest.element(),
                                createConstructor.getAnnotation(Create.class).exposure(),
                                createConstructor.getAnnotation(Create.class).frontends())) {
                            testClientWriter.createMethods(manifest, createConstructor, context())
                                    .forEach(builder::addMethod);
                        }
                    });
        }
    }

    @Override
    public void writeAdditionalFiles(List<AggregateManifest> manifests) {
        if (!manifests.isEmpty()) {
            var fileWriter = new OutputTargetFileOutput(context(), "application", OutputTarget.MAIN);
            manifests.forEach(manifest -> {
                var asyncFactories = asyncCreateFactoriesOf(manifest);
                asyncFactories.forEach(factory -> {
                    if (!factory.getParameters().isEmpty()) {
                        requestRecordWriter.writeRequestRecordForFactory(fileWriter, manifest, factory, context());
                    }
                });
                if (asyncFactories.isEmpty()) {
                    createConstructorOf(manifest).ifPresent(createConstructor -> {
                        if (!createConstructor.getParameters().isEmpty()) {
                            requestRecordWriter.writeRequestRecord(fileWriter, manifest, createConstructor, context());
                        }
                    });
                }
            });
        }
    }

    @Override
    public void writeAdditionalFiles(List<AggregateManifest> manifests, List<PolymorphicAggregateManifest> polymorphicManifests) {
        writeAdditionalFiles(manifests);
        if (!polymorphicManifests.isEmpty()) {
            var fileWriter = new OutputTargetFileOutput(context(), "application", OutputTarget.MAIN);
            polymorphicManifests.forEach(polymorphic -> writePolymorphicAdditionalFiles(fileWriter, polymorphic));
        }
    }

    private void writePolymorphicAdditionalFiles(FileOutput fileWriter, PolymorphicAggregateManifest polymorphic) {
        var grouped = groupSubtypesByPath(polymorphic);
        grouped.forEach((pathKey, entries) -> {
            if (isUnionGroup(entries)) {
                requestRecordWriter.writeUnionRequestInterface(fileWriter, polymorphic, entries, context());
            } else {
                entries.forEach(e -> {
                    if (!e.getValue().getParameters().isEmpty()) {
                        requestRecordWriter.writeRequestRecordForPolymorphic(
                                fileWriter, polymorphic, e.getKey(), e.getValue(), context());
                    }
                });
            }
        });
    }

    @Override
    public Set<TypeName> getPolymorphicServiceDependencies(PolymorphicAggregateManifest manifest) {
        return manifest.parent()
                .filter(parent -> !parent.type().parameters().isEmpty())
                .flatMap(parent -> manifest.subtypes().stream()
                        .flatMap(subtype -> createConstructorOf(subtype).stream())
                        .flatMap(ctor -> ctor.getParameters().stream())
                        .filter(p -> parent.name().equals(p.getSimpleName().toString()))
                        .filter(p -> ((javax.lang.model.type.DeclaredType) p.asType()).getTypeArguments().isEmpty())
                        .findFirst()
                        .map(p -> {
                            var parentType = parent.type().parameters().getFirst();
                            return (TypeName) ClassName.get(parentType.packageName() + ".application",
                                    parentType.simpleName() + "Repository");
                        }))
                .map(Set::of)
                .orElse(Set.of());
    }

    @Override
    public void writePolymorphicController(PolymorphicAggregateManifest manifest, TypeSpec.Builder builder) {
        var grouped = groupSubtypesByPath(manifest);
        grouped.forEach((pathKey, entries) -> {
            if (isUnionGroup(entries)) {
                var publicEntries = entries.stream()
                        .filter(e -> ExposureResolver.isExposed(
                                context(), (TypeElement) e.getKey().element(), e.getValue().getAnnotation(Create.class).exposure(), e.getValue().getAnnotation(Create.class).frontends()))
                        .toList();
                if (!publicEntries.isEmpty()) {
                    builder.addMethod(controllerWriter.createDispatchMethodForPolymorphic(manifest, publicEntries));
                }
            } else {
                entries.stream()
                        .filter(e -> ExposureResolver.isExposed(
                                context(), (TypeElement) e.getKey().element(), e.getValue().getAnnotation(Create.class).exposure(), e.getValue().getAnnotation(Create.class).frontends()))
                        .forEach(e -> builder.addMethod(
                                controllerWriter.createMethodForPolymorphic(manifest, e.getKey(), e.getValue(), context())));
            }
        });
    }

    @Override
    public void writePolymorphicService(PolymorphicAggregateManifest manifest, TypeSpec.Builder builder) {
        var grouped = groupSubtypesByPath(manifest);
        grouped.forEach((pathKey, entries) -> {
            if (isUnionGroup(entries)) {
                entries.forEach(e -> createConstructorOf(e.getKey()).ifPresent(ctor ->
                        builder.addMethod(ObservationCodeWriter.serviceMethod(context(),
                                serviceWriter.createMethodForPolymorphicUnion(manifest, e.getKey(), ctor, context()),
                                manifest.simpleName()))));
            } else {
                entries.forEach(e -> createConstructorOf(e.getKey()).ifPresent(ctor ->
                        builder.addMethod(ObservationCodeWriter.serviceMethod(context(),
                                serviceWriter.createMethodForPolymorphic(manifest, e.getKey(), ctor, context()),
                                manifest.simpleName()))));
            }
        });
    }

    @Override
    public void writePolymorphicTestClient(PolymorphicAggregateManifest manifest, TypeSpec.Builder builder) {
        var grouped = groupSubtypesByPath(manifest);
        grouped.forEach((pathKey, entries) -> {
            var publicEntries = entries.stream()
                    .filter(e -> ExposureResolver.isExposed(
                            context(), (TypeElement) e.getKey().element(), e.getValue().getAnnotation(Create.class).exposure(), e.getValue().getAnnotation(Create.class).frontends()))
                    .toList();
            if (publicEntries.isEmpty()) {
                return;
            }
            if (isUnionGroup(entries)) {
                var create = publicEntries.getFirst().getValue().getAnnotation(Create.class);
                builder.addMethod(testClientWriter.baseCreateMethodForPolymorphic(manifest, create));
                publicEntries.forEach(e -> testClientWriter.createMethodsForPolymorphicUnion(manifest, e, context())
                        .forEach(builder::addMethod));
            } else {
                publicEntries.forEach(e -> testClientWriter.createMethodsForPolymorphic(manifest, e.getKey(), e.getValue(), context())
                        .forEach(builder::addMethod));
            }
        });
    }

    private Map<String, List<Map.Entry<AggregateManifest, ExecutableElement>>> groupSubtypesByPath(
            PolymorphicAggregateManifest manifest
    ) {
        return manifest.subtypes().stream()
                .flatMap(subtype -> createConstructorOf(subtype)
                        .map(c -> Map.entry(subtype, c))
                        .stream())
                .collect(Collectors.groupingBy(
                        e -> {
                            var create = e.getValue().getAnnotation(Create.class);
                            return create.method() + "|" + create.path();
                        },
                        LinkedHashMap::new,
                        Collectors.toList()));
    }

    private static boolean isUnionGroup(List<Map.Entry<AggregateManifest, ExecutableElement>> entries) {
        return entries.size() >= 2 && entries.stream().anyMatch(e -> !e.getValue().getParameters().isEmpty());
    }

    private List<ExecutableElement> asyncCreateFactoriesOf(AggregateManifest manifest) {
        return asyncCreateFactoriesCache.computeIfAbsent(manifest, m -> {
            var factories = m.staticMethodsWith(Create.class).stream()
                    .filter(method -> m.isAsyncCommit()
                            || method.getAnnotationsByType(AsyncCommit.class).length > 0)
                    .toList();
            validateNoDuplicateMappings(factories);
            validateVoidReturnType(factories);
            return factories;
        });
    }

    private void validateVoidReturnType(List<ExecutableElement> factories) {
        factories.stream()
                .filter(factory -> factory.getReturnType().getKind() != TypeKind.VOID)
                .forEach(factory -> context().logError(
                        "[@AsyncCommit @Create] " + factory.getSimpleName() + ": method must have void return type. "
                                + "Non-void return types are silently discarded by the framework, so the event is never published.\n"
                                + "Suggested fix: change return type to void and use PublishesEvents.publishEvent(event) to emit events.",
                        factory));
    }

    private void validateNoDuplicateMappings(List<ExecutableElement> factories) {
        factories.stream()
                .collect(Collectors.groupingBy(f -> {
                    var create = f.getAnnotation(Create.class);
                    return create.method() + "|" + create.path();
                }))
                .values().stream()
                .filter(group -> group.size() > 1)
                .forEach(group -> group.stream().skip(1).forEach(duplicate -> {
                    var create = duplicate.getAnnotation(Create.class);
                    context().logError(
                            "[@Create] " + duplicate.getSimpleName() + ": multiple @Create methods share the same HTTP method (" + create.method()
                                    + ") and path (" + create.path() + ").\n"
                                    + "Suggested fix: ensure each @Create method has a unique method + path combination.",
                            duplicate);
                }));
    }

    private Optional<ExecutableElement> createConstructorOf(AggregateManifest manifest) {
        return createConstructorsCache.computeIfAbsent(manifest, m -> {
            var createConstructors = m.constructorsWith(Create.class).stream()
                    .filter(ctor -> !isPairedWithUpdate(m, ctor))
                    .toList();
            if (createConstructors.isEmpty()) {
                return Optional.empty();
            }
            if (createConstructors.size() > 1) {
                context().logError(
                        "Multiple constructors with @Create annotation found in " + m.qualifiedName(),
                        createConstructors.get(1));
            }
            return createConstructors.stream().findFirst();
        });
    }

    private boolean isPairedWithUpdate(AggregateManifest manifest, ExecutableElement ctor) {
        var create = ctor.getAnnotation(Create.class);
        var matcher = LEADING_PATH_VAR.matcher(create.path());
        if (!matcher.matches()) {
            return false;
        }
        var pathSuffix = matcher.group(2);
        return manifest.methodsWith(Update.class).stream()
                .anyMatch(m -> {
                    var update = m.getAnnotationsByType(Update.class)[0];
                    return update.method().equals(create.method()) && update.path().equals(pathSuffix);
                });
    }
}
