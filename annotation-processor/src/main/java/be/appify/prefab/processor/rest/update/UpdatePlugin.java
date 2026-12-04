package be.appify.prefab.processor.rest.update;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.AsyncCommit;
import be.appify.prefab.core.annotations.OutputTarget;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.FileOutput;
import be.appify.prefab.processor.OutputTargetFileOutput;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.RequestRecordWriter;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.operation.CreateOrUpdateBinding;
import be.appify.prefab.processor.operation.RequestGroups;
import be.appify.prefab.processor.operation.ServiceKeys;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import be.appify.prefab.processor.rest.RestOperationPlugin;
import be.appify.prefab.processor.observation.ObservationCodeWriter;
import com.palantir.javapoet.TypeSpec;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;

import static org.apache.commons.text.WordUtils.capitalize;

/**
 * Plugin responsible for generating update service methods and related request records.
 */
public class UpdatePlugin extends RestOperationPlugin {
    private final UpdateServiceWriter updateServiceWriter = new UpdateServiceWriter();
    private final UpdateRequestRecordWriter updateRequestRecordWriter = new UpdateRequestRecordWriter();
    private final Set<ExecutableElement> invalidReturnTypes = new HashSet<>();

    @Override
    public void writeService(AggregateManifest manifest, TypeSpec.Builder builder) {
        updateBindingsOf(manifest).forEach(update ->
                builder.addMethod(ObservationCodeWriter.serviceMethod(context(),
                        updateServiceWriter.updateMethod(manifest, update, context()), manifest.simpleName())));
    }

    @Override
    public void writeAdditionalFiles(List<AggregateManifest> manifests) {
        if (!manifests.isEmpty()) {
            var fileWriter = new OutputTargetFileOutput(context(), "application", OutputTarget.MAIN);
            manifests.forEach(manifest -> updateBindingsOf(manifest).forEach(update -> {
                if (!update.requestParameters().isEmpty()) {
                    updateRequestRecordWriter.writeUpdateRequestRecord(fileWriter, manifest, update,
                            context().requestParameterBuilder(), context().builderSetterPrefix());
                }
            }));
        }
    }

    @Override
    public void writeAdditionalFiles(List<AggregateManifest> manifests, List<PolymorphicAggregateManifest> polymorphicManifests) {
        writeAdditionalFiles(manifests);
        if (!polymorphicManifests.isEmpty()) {
            var fileWriter = new OutputTargetFileOutput(context(), "application", OutputTarget.MAIN);
            polymorphicManifests.forEach(polymorphic -> writePolymorphicUpdateAdditionalFiles(fileWriter, polymorphic));
        }
    }

    private void writePolymorphicUpdateAdditionalFiles(FileOutput fileWriter, PolymorphicAggregateManifest polymorphic) {
        var grouped = groupBindingsByRequest(polymorphic);
        grouped.values().stream().flatMap(List::stream).map(entry -> entry.getValue().element())
                .filter(method -> RequestGroups.declared(method).filter(String::isBlank).isPresent())
                .forEach(method -> context().logError("@RequestGroup name must not be blank.", method));
        var unionCounts = grouped.values().stream().filter(UpdatePlugin::isBindingUnionGroup)
                .collect(Collectors.groupingBy(entries -> entries.getFirst().getValue().operationName(),
                        LinkedHashMap::new, Collectors.counting()));
        unionCounts.forEach((name, count) -> {
            if (count > 1) {
                context().logError("A polymorphic aggregate can have only one request union for update '" + name
                        + "': its generated name would otherwise be duplicated. Use one @RequestGroup.",
                        polymorphic.type().asElement());
            }
        });
        grouped.forEach((pathKey, entries) -> {
            if (isBindingUnionGroup(entries) && unionCounts.get(entries.getFirst().getValue().operationName()) > 1) {
                return;
            }
            if (isBindingUnionGroup(entries)) {
                entries.forEach(e -> {
                    if (!e.getValue().requestParameters().isEmpty()) {
                        writePolymorphicUpdateRequestRecord(fileWriter, polymorphic, e.getKey(), e.getValue());
                    }
                });
                updateRequestRecordWriter.writeUnionUpdateRequestInterface(fileWriter, polymorphic, entries,
                        context().requestParameterBuilder(), context().builderSetterPrefix());
            } else {
                entries.forEach(e -> {
                    if (!e.getValue().requestParameters().isEmpty()) {
                        writePolymorphicUpdateRequestRecord(fileWriter, polymorphic, e.getKey(), e.getValue());
                    }
                });
            }
        });
    }

    private void writePolymorphicUpdateRequestRecord(
            FileOutput fileWriter,
            PolymorphicAggregateManifest polymorphic,
            AggregateManifest subtype,
            UpdateBinding update
    ) {
        var leafName = leafName(subtype.simpleName());
        var name = "%s%sRequest".formatted(leafName, capitalize(update.operationName()));
        var type = RequestRecordWriter.writeRecord(
                com.palantir.javapoet.ClassName.get(polymorphic.packageName() + ".application", name),
                update.requestParameters(),
                context().requestParameterBuilder(),
                context().builderSetterPrefix());
        fileWriter.setOriginatingElements(subtype.type().asElement());
        fileWriter.writeFile(polymorphic.packageName(), name, type);
    }

    @Override
    public void writePolymorphicService(PolymorphicAggregateManifest manifest, TypeSpec.Builder builder) {
        manifest.subtypes().forEach(subtype ->
                updateBindingsOf(subtype).forEach(update ->
                        builder.addMethod(ObservationCodeWriter.serviceMethod(context(),
                                updateServiceWriter.updateMethodForPolymorphic(manifest, subtype, update, context()),
                                manifest.simpleName()))));
    }

    /**
     * Returns the groups used to generate polymorphic update request unions.
     *
     * @param manifest the polymorphic aggregate
     * @return update bindings grouped in generation order
     */
    public Map<String, List<Map.Entry<AggregateManifest, UpdateManifest>>> groupSubtypesByRequest(
            PolymorphicAggregateManifest manifest
    ) {
        var groups = new LinkedHashMap<String, List<Map.Entry<AggregateManifest, UpdateManifest>>>();
        groupBindingsByRequest(manifest).forEach((name, entries) -> groups.put(name,
                entries.stream().map(entry -> Map.entry(entry.getKey(), legacyManifest(entry.getValue()))).toList()));
        return groups;
    }

    private Map<String, List<Map.Entry<AggregateManifest, UpdateBinding>>> groupBindingsByRequest(
            PolymorphicAggregateManifest manifest
    ) {
        return manifest.subtypes().stream()
                .flatMap(subtype -> updateBindingsOf(subtype).stream()
                        .map(update -> Map.entry(subtype, update)))
                .collect(Collectors.groupingBy(
                        e -> RequestGroups.declared(e.getValue().element())
                                .map(name -> "group:" + name + "|" + e.getValue().operationName())
                                .orElseGet(() -> "operation:" + e.getKey().qualifiedName() + "|"
                                        + e.getValue().element()),
                        LinkedHashMap::new,
                        Collectors.toList()));
    }

    /**
     * Returns whether a group generates a shared update request union.
     *
     * @param entries the update bindings in a group
     * @return whether the shared request is a union
     */
    public static boolean isUnionGroup(List<Map.Entry<AggregateManifest, UpdateManifest>> entries) {
        return entries.size() >= 2 && entries.stream()
                .anyMatch(entry -> hasRequestParameters(entry.getKey(), entry.getValue().parameters()));
    }

    private static boolean isBindingUnionGroup(List<Map.Entry<AggregateManifest, UpdateBinding>> entries) {
        return entries.size() >= 2 && entries.stream()
                .anyMatch(entry -> hasRequestParameters(entry.getKey(), entry.getValue().parameters()));
    }

    private static boolean hasRequestParameters(AggregateManifest aggregate, List<VariableManifest> parameters) {
        var parentName = aggregate.parent().map(VariableManifest::name);
        return parameters.stream()
                .anyMatch(parameter -> parentName.map(name -> !name.equals(parameter.name())).orElse(true));
    }

    private static String leafName(String simpleName) {
        var dotIndex = simpleName.lastIndexOf('.');
        return dotIndex >= 0 ? simpleName.substring(dotIndex + 1) : simpleName;
    }

    /**
     * Returns the shared update bindings excluding create-or-update pairs.
     *
     * @param manifest the aggregate or subtype
     * @return the update bindings
     */
    public List<UpdateManifest> updateMethodsOf(AggregateManifest manifest) {
        return updateBindingsOf(manifest).stream().map(UpdatePlugin::legacyManifest).toList();
    }

    private static UpdateManifest legacyManifest(UpdateBinding binding) {
        var endpoint = RestEndpointSettings.resolve(binding.element(), Update.class);
        return new UpdateManifest(binding.operationName(), binding.parameters(), binding.requestParameters(),
                binding.pathParameters(), binding.aggregateParameters(), binding.parentEntityParameters(),
                binding.asyncCommit(), endpoint.method(), endpoint.path(),
                binding.security(), binding.element());
    }

    private List<UpdateBinding> updateBindingsOf(AggregateManifest manifest) {
        var updateMethods = manifest.methodsWith(Update.class);
        updateMethods.stream()
                .filter(method -> !context().processingEnvironment().getTypeUtils()
                        .isAssignable(method.getReturnType(), manifest.element().asType()))
                .filter(invalidReturnTypes::add)
                .forEach(method -> context().logError(
                        "[@Update] " + method.getSimpleName()
                                + ": method must return the updated aggregate instance; void and non-aggregate "
                                + "return types are not supported.",
                        method));
        var parentField = manifest.parent();
        var parentFieldName = parentField.map(VariableManifest::name);
        return updateMethods.stream()
                .filter(element -> !isPairedWithCreate(manifest, element))
                .map(element -> {
                    var update = element.getAnnotationsByType(Update.class)[0];
                    var allParams = getParametersOf(element, context().processingEnvironment());
                    var pathVarNames = ServiceKeys.names(element);
                    var pathParameters = allParams.stream()
                            .filter(p -> pathVarNames.contains(p.name()))
                            .toList();
                    var requestParameters = allParams.stream()
                            .filter(p -> parentFieldName.map(pfn -> !pfn.equals(p.name())).orElse(true))
                            .filter(p -> !pathVarNames.contains(p.name()))
                            .toList();
                    var aggregateParams = allParams.stream()
                            .filter(p -> !p.type().annotationsOfType(Aggregate.class).isEmpty())
                            .toList();
                    var parentEntityParams = resolveParentEntityParameters(allParams, parentField);
                    return new UpdateBinding(
                            element.getSimpleName().toString(),
                            allParams,
                            requestParameters,
                            pathParameters,
                            aggregateParams,
                            parentEntityParams,
                            manifest.isAsyncCommit()
                                    || element.getAnnotationsByType(AsyncCommit.class).length > 0,
                            update.security(),
                            element);
                })
                .toList();
    }

    private boolean isPairedWithCreate(AggregateManifest manifest, ExecutableElement updateMethod) {
        return manifest.constructorsWith(Create.class).stream()
                .anyMatch(ctor -> CreateOrUpdateBinding.updateOf(manifest, ctor)
                        .filter(updateMethod::equals).isPresent());
    }

    private List<VariableManifest> resolveParentEntityParameters(
            List<VariableManifest> allParams,
            Optional<VariableManifest> parentField
    ) {
        if (parentField.isEmpty()) {
            return List.of();
        }
        var field = parentField.get();
        return allParams.stream()
                .filter(p -> p.name().equals(field.name()))
                .filter(p -> !p.type().simpleName().equals(field.type().simpleName()))
                .toList();
    }

    private List<VariableManifest> getParametersOf(Element method,
            ProcessingEnvironment processingEnvironment) {
        return ((ExecutableElement) method).getParameters()
                .stream()
                .map(element -> VariableManifest.of(element, processingEnvironment))
                .toList();
    }
}
