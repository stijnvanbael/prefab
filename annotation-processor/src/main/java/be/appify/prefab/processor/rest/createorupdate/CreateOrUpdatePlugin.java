package be.appify.prefab.processor.rest.createorupdate;

import be.appify.prefab.core.annotations.OutputTarget;
import be.appify.prefab.core.annotations.AsyncCommit;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.OutputTargetFileOutput;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.PrefabPlugin;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.operation.CreateOrUpdateBinding;
import be.appify.prefab.processor.operation.ServiceKeys;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import be.appify.prefab.processor.rest.create.CreateRequestRecordWriter;
import be.appify.prefab.processor.rest.create.CreateServiceWriter;
import be.appify.prefab.processor.rest.update.UpdateManifest;
import be.appify.prefab.processor.rest.update.UpdateBinding;
import be.appify.prefab.processor.observation.ObservationCodeWriter;
import com.palantir.javapoet.TypeSpec;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import javax.lang.model.element.ExecutableElement;

/**
 * Generates shared service methods for explicitly declared create-or-update operations.
 */
public class CreateOrUpdatePlugin implements PrefabPlugin {
    private final CreateOrUpdateServiceWriter serviceWriter = new CreateOrUpdateServiceWriter();
    private final CreateRequestRecordWriter requestRecordWriter = new CreateRequestRecordWriter();
    private final java.util.Map<AggregateManifest, List<CreateOrUpdatePair>> pairsCache =
            new java.util.concurrent.ConcurrentHashMap<>();
    private PrefabContext context;

    @Override
    public void initContext(PrefabContext context) {
        this.context = context;
    }

    @Override
    public void writeService(AggregateManifest manifest, TypeSpec.Builder builder) {
        pairsOf(manifest).forEach(pair ->
                builder.addMethod(ObservationCodeWriter.serviceMethod(context,
                        serviceWriter.createOrUpdateMethod(manifest, pair, context), manifest.simpleName())));
    }

    @Override
    public void writeAdditionalFiles(List<AggregateManifest> manifests) {
        if (!manifests.isEmpty()) {
            var fileWriter = new OutputTargetFileOutput(context, "application", OutputTarget.MAIN);
            manifests.forEach(manifest ->
                    pairsOf(manifest).forEach(pair -> {
                        var parent = CreateServiceWriter.parentFieldName(manifest);
                        var pathVarNames = CreateOrUpdateBinding.keys(pair.createConstructor(),
                                pair.update().element(), parent);
                        var params = pair.createConstructor().getParameters().stream()
                                .map(p -> VariableManifest.of(p, context.processingEnvironment()))
                                .toList();
                        var hasBodyParams = params.stream()
                                .anyMatch(p -> !pathVarNames.contains(p.name()));
                        if (hasBodyParams) {
                            requestRecordWriter.writeRequestRecord(fileWriter, manifest, pair.createConstructor(),
                                    context, pathVarNames);
                        }
                    }));
        }
    }

    /**
     * Returns the current shared create-or-update bindings for the given manifest.
     *
     * @param manifest the aggregate
     * @return its create-or-update bindings
     */
    public List<CreateOrUpdateManifest> createOrUpdatePairsOf(AggregateManifest manifest) {
        return pairsOf(manifest).stream().map(pair -> {
            var update = pair.update();
            var endpoint = RestEndpointSettings.resolve(update.element(), Update.class);
            return new CreateOrUpdateManifest(pair.createConstructor(), new UpdateManifest(
                    update.operationName(), update.parameters(), update.requestParameters(), update.pathParameters(),
                    update.aggregateParameters(), update.parentEntityParameters(), update.stateful(),
                    update.asyncCommit(), endpoint.method(), endpoint.path(), update.security(), update.element()),
                    pair.lookupVariable());
        }).toList();
    }

    private List<CreateOrUpdatePair> pairsOf(AggregateManifest manifest) {
        return pairsCache.computeIfAbsent(manifest, m -> buildPairs(m, context));
    }

    private List<CreateOrUpdatePair> buildPairs(AggregateManifest manifest, PrefabContext context) {
        manifest.constructorsWith(CreateOrUpdate.class).stream()
                .filter(ctor -> ctor.getAnnotation(Create.class) == null)
                .forEach(ctor -> context.logError("[@CreateOrUpdate] the constructor must also declare @Create.", ctor));
        var pairedConstructors = manifest.constructorsWith(CreateOrUpdate.class).stream()
                .filter(ctor -> ctor.getAnnotation(Create.class) != null)
                .toList();
        if (pairedConstructors.size() > 1) {
            context.logError("[@CreateOrUpdate] only one create-or-update constructor is supported per aggregate.",
                    pairedConstructors.get(1));
            return List.of();
        }
        return manifest.constructorsWith(Create.class).stream()
                .flatMap(ctor -> findPairedUpdate(manifest, ctor, context).stream())
                .toList();
    }

    private Optional<CreateOrUpdatePair> findPairedUpdate(
            AggregateManifest manifest, ExecutableElement ctor, PrefabContext context) {
        var binding = ctor.getAnnotation(CreateOrUpdate.class);
        if (binding == null) {
            return Optional.empty();
        }
        var update = CreateOrUpdateBinding.updateOf(manifest, ctor);
        if (update.isEmpty()) {
            context.logError("[@CreateOrUpdate] update must name exactly one @Update method.", ctor);
            return Optional.empty();
        }
        if (manifest.isAsyncCommit() || ctor.getAnnotation(AsyncCommit.class) != null
                || update.orElseThrow().getAnnotation(AsyncCommit.class) != null) {
            context.logError("[@CreateOrUpdate] asynchronous create or update operations cannot be combined.", ctor);
            return Optional.empty();
        }
        if (binding.lookupKey().isBlank() || ctor.getParameters().stream()
                .noneMatch(parameter -> parameter.getSimpleName().contentEquals(binding.lookupKey()))) {
            context.logError("[@CreateOrUpdate] lookupKey must name a create constructor parameter.", ctor);
            return Optional.empty();
        }
        if (ServiceKeys.isReserved(binding.lookupKey())) {
            context.logError("[@CreateOrUpdate] lookupKey '" + binding.lookupKey()
                    + "' is reserved by generated code.", ctor);
            return Optional.empty();
        }
        var parentName = CreateServiceWriter.parentFieldName(manifest);
        if (parentName.isPresent() && ctor.getParameters().stream()
                .noneMatch(parameter -> parameter.getSimpleName().contentEquals(parentName.orElseThrow()))) {
            context.logError("[@CreateOrUpdate] the create constructor must accept the parent reference.", ctor);
            return Optional.empty();
        }
        if (parentName.filter(binding.lookupKey()::equals).isPresent()) {
            context.logError("[@CreateOrUpdate] lookupKey cannot be the parent reference.", ctor);
            return Optional.empty();
        }
        var keyNames = new HashSet<>(CreateOrUpdateBinding.additionalKeys(ctor, update.orElseThrow(), parentName));
        keyNames.add(binding.lookupKey());
        if (parentName.map(name -> keyNames.contains(name + "Id")).orElse(false)) {
            context.logError("[@CreateOrUpdate] a key cannot use the generated parent id parameter name.", ctor);
            return Optional.empty();
        }
        var invalidKey = java.util.stream.Stream.concat(
                        ctor.getParameters().stream(), update.orElseThrow().getParameters().stream())
                .filter(parameter -> keyNames.contains(parameter.getSimpleName().toString()))
                .map(parameter -> VariableManifest.of(parameter, context.processingEnvironment()))
                .filter(parameter -> !parameter.type().is(String.class)
                        && !(parameter.type().isSingleValueType()
                        && parameter.type().fields().getFirst().type().is(String.class)))
                .findFirst();
        if (invalidKey.isPresent()) {
            context.logError("[@CreateOrUpdate] lookup and path keys must be String or a single-String value type.",
                    invalidKey.orElseThrow().element());
            return Optional.empty();
        }
        return Optional.of(new CreateOrUpdatePair(
                ctor, buildUpdateBinding(update.orElseThrow(), manifest, context), binding.lookupKey()));
    }

    private UpdateBinding buildUpdateBinding(ExecutableElement method, AggregateManifest manifest,
            PrefabContext context) {
        var update = method.getAnnotationsByType(Update.class)[0];
        var allParams = method.getParameters().stream()
                .map(p -> VariableManifest.of(p, context.processingEnvironment()))
                .toList();
        var pathVarNames = ServiceKeys.names(method);
        var parentField = manifest.parent();
        var parentFieldName = parentField.map(VariableManifest::name);
        var pathParameters = allParams.stream()
                .filter(p -> pathVarNames.contains(p.name()))
                .toList();
        var requestParameters = allParams.stream()
                .filter(p -> parentFieldName.map(pfn -> !pfn.equals(p.name())).orElse(true))
                .filter(p -> !pathVarNames.contains(p.name()))
                .toList();
        return new UpdateBinding(
                method.getSimpleName().toString(),
                allParams,
                requestParameters,
                pathParameters,
                List.of(),
                List.of(),
                method.getReturnType().toString().equals("void"),
                false,
                update.security(),
                method);
    }

}
