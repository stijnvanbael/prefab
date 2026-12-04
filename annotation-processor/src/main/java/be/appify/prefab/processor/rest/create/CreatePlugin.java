package be.appify.prefab.processor.rest.create;

import be.appify.prefab.core.annotations.AsyncCommit;
import be.appify.prefab.core.annotations.OutputTarget;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.FileOutput;
import be.appify.prefab.processor.OutputTargetFileOutput;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.operation.CreateOrUpdateBinding;
import be.appify.prefab.processor.operation.RequestGroups;
import be.appify.prefab.processor.rest.RestOperationPlugin;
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
import java.util.stream.Collectors;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.type.TypeKind;

/**
 * Generates shared service methods and request records for {@code @Create} operations.
 */
public class CreatePlugin extends RestOperationPlugin {
    private final CreateServiceWriter serviceWriter = new CreateServiceWriter();
    private final AsyncCreateServiceWriter asyncServiceWriter = new AsyncCreateServiceWriter();
    private final CreateRequestRecordWriter requestRecordWriter = new CreateRequestRecordWriter();
    private final Map<AggregateManifest, Optional<ExecutableElement>> createConstructorsCache =
            Collections.synchronizedMap(new WeakHashMap<>());
    private final Map<AggregateManifest, List<ExecutableElement>> asyncCreateFactoriesCache =
            Collections.synchronizedMap(new WeakHashMap<>());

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
        var grouped = groupSubtypesByRequest(polymorphic);
        grouped.values().stream().flatMap(List::stream).map(Map.Entry::getValue)
                .filter(constructor -> RequestGroups.declared(constructor).filter(String::isBlank).isPresent())
                .forEach(constructor -> context().logError("@RequestGroup name must not be blank.", constructor));
        if (grouped.values().stream().filter(CreatePlugin::isUnionGroup).count() > 1) {
            context().logError("A polymorphic aggregate can have only one create request union: its generated name "
                    + "would otherwise be duplicated. Use one @RequestGroup or separate non-grouped creates.",
                    polymorphic.type().asElement());
            return;
        }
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
    public void writePolymorphicService(PolymorphicAggregateManifest manifest, TypeSpec.Builder builder) {
        var grouped = groupSubtypesByRequest(manifest);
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

    /**
     * Returns the groups used to generate polymorphic service methods and request types.
     *
     * @param manifest the polymorphic aggregate
     * @return subtype constructors grouped by their declared shared request
     */
    public Map<String, List<Map.Entry<AggregateManifest, ExecutableElement>>> groupSubtypesByRequest(
            PolymorphicAggregateManifest manifest
    ) {
        return manifest.subtypes().stream()
                .flatMap(subtype -> createConstructorOf(subtype)
                        .map(c -> Map.entry(subtype, c))
                        .stream())
                .collect(Collectors.groupingBy(
                        e -> RequestGroups.declared(e.getValue())
                                .map(name -> "group:" + name)
                                .orElseGet(() -> "operation:" + e.getKey().qualifiedName()),
                        LinkedHashMap::new,
                        Collectors.toList()));
    }

    /**
     * Reports whether a group uses the shared polymorphic request union.
     *
     * @param entries the group of subtype constructors
     * @return whether the shared service uses a union
     */
    public static boolean isUnionGroup(List<Map.Entry<AggregateManifest, ExecutableElement>> entries) {
        return entries.size() >= 2 && entries.stream().anyMatch(e -> !e.getValue().getParameters().isEmpty());
    }

    /**
     * Returns the asynchronous factory methods used by the shared service.
     *
     * @param manifest the aggregate
     * @return its async create factories
     */
    public List<ExecutableElement> asyncCreateFactoriesOf(AggregateManifest manifest) {
        return asyncCreateFactoriesCache.computeIfAbsent(manifest, m -> {
            var factories = m.staticMethodsWith(Create.class).stream()
                    .filter(method -> m.isAsyncCommit()
                            || method.getAnnotationsByType(AsyncCommit.class).length > 0)
                    .toList();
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

    /**
     * Returns the constructor used by the shared create service, excluding create-or-update pairs.
     *
     * @param manifest the aggregate
     * @return the selected constructor, if one exists
     */
    public Optional<ExecutableElement> createConstructorOf(AggregateManifest manifest) {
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
        return CreateOrUpdateBinding.updateOf(manifest, ctor).isPresent();
    }
}
