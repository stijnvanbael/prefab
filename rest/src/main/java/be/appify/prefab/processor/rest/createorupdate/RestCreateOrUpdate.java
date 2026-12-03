package be.appify.prefab.processor.rest.createorupdate;

import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.operation.Access;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.ExposureResolver;
import be.appify.prefab.processor.rest.PathVariables;
import be.appify.prefab.processor.rest.RestPathBindings;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import com.palantir.javapoet.TypeSpec;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import javax.lang.model.element.TypeElement;

/**
 * REST contributions for selected create-or-update pairs.
 */
public final class RestCreateOrUpdate {
    private static final Pattern LEADING_KEY = Pattern.compile("^/\\{\\w+}(.*)$");
    private final PrefabContext context;
    private final CreateOrUpdatePlugin plugin;

    /**
     * Creates the contributor using the shared service bindings.
     */
    public RestCreateOrUpdate(PrefabContext context, CreateOrUpdatePlugin plugin) {
        this.context = context;
        this.plugin = plugin;
    }

    /**
     * Adds controller methods for selected pairs.
     */
    public void writeController(AggregateManifest manifest, List<Operation> exposed, TypeSpec.Builder builder) {
        validateUnpairedRouteCollisions(exposed);
        selectedPairs(manifest, exposed).forEach(pair -> {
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
        selectedPairs(manifest, exposed).forEach(pair ->
                new CreateOrUpdateTestClientWriter().createOrUpdateMethods(manifest, pair, context)
                        .forEach(builder::addMethod));
    }

    private List<CreateOrUpdateManifest> selectedPairs(AggregateManifest manifest, List<Operation> exposed) {
        return plugin.createOrUpdatePairsOf(manifest).stream()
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
}
