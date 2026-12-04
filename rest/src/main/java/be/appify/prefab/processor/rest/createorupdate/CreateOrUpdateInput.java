package be.appify.prefab.processor.rest.createorupdate;

import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.operation.CreateOrUpdateBinding;
import be.appify.prefab.processor.operation.ParameterRole;
import be.appify.prefab.processor.rest.PathVariables;
import be.appify.prefab.processor.rest.RestOperationInput;
import be.appify.prefab.processor.rest.create.CreateServiceWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

record CreateOrUpdateInput(
        RestOperationInput transport,
        RestOperationInput shared,
        Optional<String> parent,
        List<String> additionalKeys,
        Set<String> paths
) {
    static CreateOrUpdateInput of(AggregateManifest manifest, CreateOrUpdateManifest pair,
            String path, PrefabContext context) {
        var parent = CreateServiceWriter.parentFieldName(manifest);
        var operation = pair.operation();
        var additionalKeys = operation
                .map(create -> create.service().parametersWith(ParameterRole.KEY).stream()
                        .map(parameter -> parameter.name())
                        .filter(name -> !name.equals(pair.lookupVariable()))
                        .toList())
                .orElseGet(() -> CreateOrUpdateBinding.additionalKeys(pair.createConstructor(),
                        pair.updateManifest().element(), parent));
        var keys = operation
                .map(create -> create.service().parametersWith(ParameterRole.KEY).stream()
                        .map(parameter -> parameter.name())
                        .collect(java.util.stream.Collectors.toSet()))
                .orElseGet(() -> CreateOrUpdateBinding.keys(
                        pair.createConstructor(), pair.updateManifest().element(), parent));
        var paths = PathVariables.extractFrom(path);
        var createParams = pair.createConstructor().getParameters().stream()
                .map(parameter -> VariableManifest.of(parameter, context.processingEnvironment())).toList();
        var allParams = new ArrayList<>(createParams);
        pair.updateManifest().parameters().stream()
                .filter(parameter -> additionalKeys.contains(parameter.name()))
                .filter(parameter -> allParams.stream().noneMatch(existing -> existing.name().equals(parameter.name())))
                .forEach(allParams::add);
        return new CreateOrUpdateInput(
                new RestOperationInput(allParams, parent, keys, paths, context),
                new RestOperationInput(createParams, parent, keys, paths, context),
                parent, additionalKeys, paths);
    }

    boolean needsAdapter() {
        return !transport.body().stream().map(VariableManifest::name).toList()
                .equals(shared.sharedBody().stream().map(VariableManifest::name).toList());
    }
}
