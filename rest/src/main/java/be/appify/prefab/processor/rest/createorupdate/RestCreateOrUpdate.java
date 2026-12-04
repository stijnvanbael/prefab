package be.appify.prefab.processor.rest.createorupdate;

import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.annotations.AsyncCommit;
import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.operation.Access;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.operation.OperationField;
import be.appify.prefab.processor.operation.ParameterRole;
import be.appify.prefab.processor.operation.ServiceParameter;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.ExposureResolver;
import be.appify.prefab.processor.rest.PathVariables;
import be.appify.prefab.processor.rest.RestPathBindings;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import be.appify.prefab.processor.rest.update.UpdateManifest;
import com.palantir.javapoet.TypeSpec;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeKind;

/**
 * REST contributions for selected create-or-update pairs.
 */
public final class RestCreateOrUpdate {
    private static final Pattern LEADING_KEY = Pattern.compile("^/\\{\\w+}(.*)$");
    private final PrefabContext context;
    private final java.util.Optional<CreateOrUpdatePlugin> plugin;

    /**
     * Creates the contributor using the shared service bindings.
     */
    public RestCreateOrUpdate(PrefabContext context, CreateOrUpdatePlugin plugin) {
        this.context = context;
        this.plugin = java.util.Optional.of(plugin);
    }

    /** Creates the contributor for paired operations selected from the frontend-neutral operation model. */
    public RestCreateOrUpdate(PrefabContext context) {
        this.context = context;
        this.plugin = java.util.Optional.empty();
    }

    /**
     * Adds controller methods for selected pairs.
     */
    public void writeController(AggregateManifest manifest, List<Operation> exposed, TypeSpec.Builder builder) {
        writeController(manifest, exposed, selectedPairs(manifest, exposed), builder);
    }

    /** Adds controller methods for paired operations selected from the frontend-neutral operation model. */
    public void writeController(
            AggregateManifest manifest,
            AggregateOperations aggregate,
            List<Operation> exposed,
            TypeSpec.Builder builder
    ) {
        writeController(manifest, exposed, selectedPairs(manifest, aggregate, exposed), builder);
    }

    private void writeController(
            AggregateManifest manifest,
            List<Operation> exposed,
            List<CreateOrUpdateManifest> pairs,
            TypeSpec.Builder builder
    ) {
        validateUnpairedRouteCollisions(exposed);
        pairs.forEach(pair -> {
            var create = pair.createConstructor().getAnnotation(Create.class);
            var update = pair.updateManifest().element().getAnnotation(Update.class);
            var createRoute = RestEndpointSettings.resolve(pair.createConstructor(), Create.class);
            var updateRoute = RestEndpointSettings.resolve(pair.updateManifest().element(), Update.class);
            var lookupInPath = PathVariables.extractFrom(createRoute.path()).contains(pair.lookupVariable());
            var expectedPath = lookupInPath ? "/{" + pair.lookupVariable() + "}" + updateRoute.path()
                    : updateRoute.path();
            if (!createRoute.path().equals(expectedPath)
                    || !createRoute.method().equals(updateRoute.method())) {
                context.logError(
                        "A REST create-or-update endpoint requires matching create and update routes; "
                                + "a lookupKey in the route must lead the create path.", pair.createConstructor());
            } else if (!Access.of(create.security()).expression().equals(Access.of(update.security()).expression())) {
                context.logError(
                        "Create and update operations sharing a REST endpoint must use the same security "
                                + "rule. Use matching @Security settings or separate REST routes.", pair.createConstructor());
            } else if (!hasValidPathBindings(manifest, pair, createRoute.path())) {
                return;
            } else {
                builder.addMethod(new CreateOrUpdateControllerWriter().createOrUpdateMethod(manifest, pair, context));
            }
        });
    }

    private boolean hasValidPathBindings(AggregateManifest manifest, CreateOrUpdateManifest pair, String path) {
        var parentPathVariable = manifest.parent()
                .filter(parent -> !parent.type().parameters().isEmpty())
                .map(ControllerUtil::parentPathVariable);
        return RestPathBindings.validate(
                context,
                List.of(pair.createConstructor(), pair.updateManifest().element()),
                PathVariables.extractFrom(path), parentPathVariable.map(Set::of).orElseGet(Set::of),
                "@CreateOrUpdate", false, true, true);
    }

    private void validateUnpairedRouteCollisions(List<Operation> exposed) {
        var updates = exposed.stream().filter(Operation.Update.class::isInstance)
                .map(Operation.Update.class::cast).toList();
        exposed.stream().filter(Operation.Create.class::isInstance).map(Operation.Create.class::cast)
                .filter(create -> create.lookupKey().isEmpty())
                .forEach(create -> {
                    var createRoute = RestEndpointSettings.resolve(create.source(), Create.class);
                    var matcher = LEADING_KEY.matcher(createRoute.path());
                    if (matcher.matches() && updates.stream().anyMatch(update -> {
                        var updateRoute = RestEndpointSettings.resolve(update.source(), Update.class);
                        return createRoute.method().equals(updateRoute.method())
                                && matcher.group(1).equals(updateRoute.path());
                    })) {
                        context.logError(
                                "Create and update operations share a REST route. Declare "
                                        + "@CreateOrUpdate explicitly or assign distinct routes.", create.source());
                    }
                });
    }

    /**
     * Adds test-client methods for selected pairs.
     */
    public void writeClient(AggregateManifest manifest, List<Operation> exposed, TypeSpec.Builder builder) {
        writeClientPairs(manifest, selectedPairs(manifest, exposed), builder);
    }

    /** Adds test-client methods for paired operations selected from the frontend-neutral operation model. */
    public void writeClient(
            AggregateManifest manifest,
            AggregateOperations aggregate,
            List<Operation> exposed,
            TypeSpec.Builder builder
    ) {
        writeClientPairs(manifest, selectedPairs(manifest, aggregate, exposed), builder);
    }

    private void writeClientPairs(
            AggregateManifest manifest,
            List<CreateOrUpdateManifest> pairs,
            TypeSpec.Builder builder
    ) {
        pairs.forEach(pair ->
                new CreateOrUpdateTestClientWriter().createOrUpdateMethods(manifest, pair, context)
                        .forEach(builder::addMethod));
    }

    private List<CreateOrUpdateManifest> selectedPairs(AggregateManifest manifest, List<Operation> exposed) {
        return legacyPlugin().createOrUpdatePairsOf(manifest).stream()
                .filter(pair -> exposed.stream().anyMatch(operation ->
                        operation instanceof Operation.Create && operation.source().equals(pair.createConstructor())))
                .filter(pair -> {
                    var update = pair.updateManifest().element().getAnnotation(Update.class);
                    return ExposureResolver.isExposed(
                            context, (TypeElement) manifest.element(),
                            update.exposure(), update.frontends());
                })
                .toList();
    }

    private List<CreateOrUpdateManifest> selectedPairs(
            AggregateManifest manifest,
            AggregateOperations aggregate,
            List<Operation> exposed
    ) {
        return aggregate.operationsOf(Operation.Create.class).stream()
                .filter(exposed::contains)
                .filter(operation -> operation.lookupKey().isPresent())
                .map(operation -> createOrUpdateManifest(manifest, operation))
                .toList();
    }

    private CreateOrUpdateManifest createOrUpdateManifest(
            AggregateManifest manifest,
            Operation.Create operation
    ) {
        var createConstructor = (ExecutableElement) operation.source();
        var pairedUpdate = operation.pairedUpdate().orElseThrow(() ->
                new IllegalStateException("A paired create operation must include its update metadata."));
        var updateElement = (ExecutableElement) pairedUpdate.source();
        var parameters = updateElement.getParameters().stream()
                .map(parameter -> VariableManifest.of(parameter, context.processingEnvironment()))
                .toList();
        var inputFields = pairedUpdate.input().fields().stream()
                .map(OperationField::name)
                .collect(Collectors.toSet());
        var serviceKeys = pairedUpdate.parameters().stream()
                .filter(parameter -> parameter.role() == ParameterRole.KEY)
                .map(ServiceParameter::name)
                .collect(Collectors.toSet());
        var requestParameters = parameters.stream()
                .filter(parameter -> inputFields.contains(parameter.name()))
                .toList();
        var pathParameters = parameters.stream()
                .filter(parameter -> serviceKeys.contains(parameter.name()))
                .toList();
        var aggregateParameters = parameters.stream()
                .filter(parameter -> !parameter.type().annotationsOfType(Aggregate.class).isEmpty())
                .toList();
        var parent = manifest.parent();
        var parentEntityParameters = parameters.stream()
                .filter(parameter -> parent.map(field -> field.name().equals(parameter.name())).orElse(false))
                .filter(parameter -> parent.map(field -> !field.type().simpleName()
                .equals(parameter.type().simpleName())).orElse(false))
                .toList();
        var endpoint = RestEndpointSettings.resolve(updateElement, Update.class);
        var annotation = Objects.requireNonNull(updateElement.getAnnotation(Update.class),
                "The paired update metadata must originate from an @Update method");
        var updateManifest = new UpdateManifest(
                pairedUpdate.command(),
                parameters,
                requestParameters,
                pathParameters,
                aggregateParameters,
                parentEntityParameters,
                updateElement.getReturnType().getKind() != TypeKind.VOID,
                manifest.isAsyncCommit() || updateElement.getAnnotation(AsyncCommit.class) != null,
                endpoint.method(),
                endpoint.path(),
                annotation.security(),
                updateElement);
        return new CreateOrUpdateManifest(
                createConstructor, updateManifest, operation.lookupKey().orElseThrow(),
                Optional.of(operation));
    }

    private CreateOrUpdatePlugin legacyPlugin() {
        return plugin.orElseThrow(() -> new IllegalStateException(
                "The legacy REST plugin is required for manifest-based create-or-update generation."));
    }
}
