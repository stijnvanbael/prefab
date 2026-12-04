package be.appify.prefab.processor.rest.create;

import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.operation.RequestGroups;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.PathVariables;
import be.appify.prefab.processor.rest.PolymorphicRestRequestWriter;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import be.appify.prefab.processor.rest.RestPathBindings;
import be.appify.prefab.processor.rest.UnionSecurity;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.TypeSpec;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;

/**
 * REST contributions for selected create operations.
 */
public final class RestCreate {
    private final PrefabContext context;
    private final Optional<CreatePlugin> plugin;
    private final CreateControllerWriter controller = new CreateControllerWriter();
    private final AsyncCreateControllerWriter asyncController = new AsyncCreateControllerWriter();
    private final CreateTestClientWriter client = new CreateTestClientWriter();

    /**
     * Creates the contributor using the shared create service bindings.
     */
    public RestCreate(PrefabContext context, CreatePlugin plugin) {
        this.context = context;
        this.plugin = Optional.of(plugin);
    }

    /**
     * Creates the contributor for regular operations selected from the frontend-neutral operation model.
     */
    public RestCreate(PrefabContext context) {
        this.context = context;
        this.plugin = Optional.empty();
    }

    /**
     * Adds controller methods for selected regular and asynchronous creates.
     */
    public void writeController(AggregateManifest manifest, List<Operation> exposed, TypeSpec.Builder builder) {
        var factories = legacyPlugin().asyncCreateFactoriesOf(manifest);
        if (!factories.isEmpty()) {
            var selected = factories.stream()
                    .filter(factory -> isSelected(exposed, Operation.AsyncCreate.class, factory))
                    .filter(factory -> hasValidPathBindings(manifest, factory, true))
                    .toList();
            validateNoDuplicateMappings(selected);
            selected.forEach(factory -> builder.addMethod(asyncController.createMethod(manifest, factory, context)));
        } else {
            legacyPlugin().createConstructorOf(manifest)
                    .filter(constructor -> isSelected(exposed, Operation.Create.class, constructor))
                    .filter(constructor -> hasValidPathBindings(manifest, constructor, true))
                    .ifPresent(constructor -> builder.addMethod(controller.createMethod(manifest, constructor, context)));
        }
    }

    /** Adds regular create controller methods selected from the frontend-neutral operation model. */
    public void writeController(
            AggregateManifest manifest,
            AggregateOperations aggregate,
            List<Operation> exposed,
            TypeSpec.Builder builder
    ) {
        var selectedOperations = aggregate.operations().stream().filter(exposed::contains).toList();
        var asyncFactories = selectedOperations.stream()
                .filter(Operation.AsyncCreate.class::isInstance)
                .map(Operation::source)
                .map(ExecutableElement.class::cast)
                .toList();
        if (!asyncFactories.isEmpty()) {
            var selected = asyncFactories.stream()
                    .filter(factory -> hasValidPathBindings(manifest, factory, true))
                    .toList();
            validateNoDuplicateMappings(selected);
            selected.forEach(factory -> builder.addMethod(asyncController.createMethod(manifest, factory, context)));
            return;
        }
        selectedOperations.stream()
                .filter(Operation.Create.class::isInstance)
                .map(Operation.Create.class::cast)
                .filter(operation -> operation.lookupKey().isEmpty())
                .map(Operation::source)
                .map(ExecutableElement.class::cast)
                .findFirst()
                .filter(constructor -> hasValidPathBindings(manifest, constructor, true))
                .ifPresent(constructor -> builder.addMethod(controller.createMethod(manifest, constructor, context)));
    }

    /**
     * Adds test-client methods for selected regular and asynchronous creates.
     */
    public void writeClient(AggregateManifest manifest, List<Operation> exposed, TypeSpec.Builder builder) {
        var factories = legacyPlugin().asyncCreateFactoriesOf(manifest);
        if (!factories.isEmpty()) {
            factories.stream()
                    .filter(factory -> isSelected(exposed, Operation.AsyncCreate.class, factory))
                    .filter(factory -> hasValidPathBindings(manifest, factory, false))
                    .forEach(factory -> client.asyncCreateMethods(manifest, factory, context).forEach(builder::addMethod));
        } else {
            legacyPlugin().createConstructorOf(manifest)
                    .filter(constructor -> isSelected(exposed, Operation.Create.class, constructor))
                    .filter(constructor -> hasValidPathBindings(manifest, constructor, false))
                    .ifPresent(constructor -> client.createMethods(manifest, constructor, context)
                            .forEach(builder::addMethod));
        }
    }

    /** Adds regular create test-client methods selected from the frontend-neutral operation model. */
    public void writeClient(
            AggregateManifest manifest,
            AggregateOperations aggregate,
            List<Operation> exposed,
            TypeSpec.Builder builder
    ) {
        var selectedOperations = aggregate.operations().stream().filter(exposed::contains).toList();
        var asyncFactories = selectedOperations.stream()
                .filter(Operation.AsyncCreate.class::isInstance)
                .map(Operation::source)
                .map(ExecutableElement.class::cast)
                .toList();
        if (!asyncFactories.isEmpty()) {
            asyncFactories.stream()
                    .filter(factory -> hasValidPathBindings(manifest, factory, false))
                    .forEach(factory -> client.asyncCreateMethods(manifest, factory, context)
                            .forEach(builder::addMethod));
            return;
        }
        selectedOperations.stream()
                .filter(Operation.Create.class::isInstance)
                .map(Operation.Create.class::cast)
                .filter(operation -> operation.lookupKey().isEmpty())
                .map(Operation::source)
                .map(ExecutableElement.class::cast)
                .findFirst()
                .filter(constructor -> hasValidPathBindings(manifest, constructor, false))
                .ifPresent(constructor -> client.createMethods(manifest, constructor, context)
                        .forEach(builder::addMethod));
    }

    /**
     * Adds controller methods for selected polymorphic creates.
     */
    public void writeController(PolymorphicAggregateManifest manifest, List<Operation> exposed, TypeSpec.Builder builder) {
        writeController(manifest, routes(manifest, exposed), exposed, builder);
    }

    /** Adds polymorphic create methods grouped from the frontend-neutral operation model. */
    public void writeController(
            PolymorphicAggregateManifest manifest,
            AggregateOperations aggregate,
            List<Operation> exposed,
            TypeSpec.Builder builder
    ) {
        writeController(manifest, operationRoutes(manifest, aggregate, exposed), exposed, builder);
    }

    private void writeController(
            PolymorphicAggregateManifest manifest,
            Map<String, List<RouteEntry>> routes,
            List<Operation> exposed,
            TypeSpec.Builder builder
    ) {
        routes.values().forEach(route -> {
            if (!compatible(route, manifest, true)) {
                return;
            }
            var entries = route.getFirst().group();
            var selected = route.stream().map(RouteEntry::entry).toList();
            if (!selected.stream().allMatch(entry -> hasValidPathBindings(
                    manifest, entry.getValue(), true))) {
                return;
            }
            if (isUnionGroup(entries)) {
                var parts = PolymorphicCreateParts.union(manifest, selected, context, true);
                if (parts.isEmpty()) {
                    return;
                }
                var methodName = methodName(route, routes);
                var requestTypeName = capitalize(methodName) + "Request";
                var requestType = new PolymorphicRestRequestWriter(context)
                        .writeCreate(manifest, requestTypeName, entries);
                if (UnionSecurity.validate(
                        context,
                        (TypeElement) manifest.type().asElement(),
                        selected.stream().map(entry -> entry.getValue().getAnnotation(Create.class).security()).toList())) {
                    builder.addMethod(controller.createDispatchMethodForPolymorphic(
                            manifest, selected, selected.size() != entries.size(), methodName, requestType, context,
                            parts.orElseThrow(), false));
                    if (!parts.orElseThrow().isEmpty()) {
                        builder.addMethod(controller.createDispatchMethodForPolymorphic(
                                manifest, selected, selected.size() != entries.size(), methodName + "Multipart",
                                requestType, context, parts.orElseThrow(), true));
                    }
                }
            } else if (selected.size() > 1) {
                context.logError(
                        "Polymorphic REST create operations without a request body cannot share "
                                + "an endpoint. Assign a distinct @RestEndpoint route to each exposed variant.",
                        manifest.type().asElement());
            } else {
                if (PolymorphicCreateParts.union(manifest, selected, context, true).isPresent()) {
                    selected.forEach(entry -> builder.addMethod(controller.createMethodForPolymorphic(
                            manifest, entry.getKey(), entry.getValue(), context)));
                }
            }
        });
    }

    /**
     * Adds test-client methods for selected polymorphic creates.
     */
    public void writeClient(PolymorphicAggregateManifest manifest, List<Operation> exposed, TypeSpec.Builder builder) {
        writeClient(manifest, routes(manifest, exposed), exposed, builder);
    }

    /** Adds polymorphic create-client methods grouped from the frontend-neutral operation model. */
    public void writeClient(
            PolymorphicAggregateManifest manifest,
            AggregateOperations aggregate,
            List<Operation> exposed,
            TypeSpec.Builder builder
    ) {
        writeClient(manifest, operationRoutes(manifest, aggregate, exposed), exposed, builder);
    }

    private void writeClient(
            PolymorphicAggregateManifest manifest,
            Map<String, List<RouteEntry>> routes,
            List<Operation> exposed,
            TypeSpec.Builder builder
    ) {
        routes.values().forEach(route -> {
            if (!compatible(route, manifest, false)) {
                return;
            }
            var entries = route.getFirst().group();
            var selected = route.stream().map(RouteEntry::entry).toList();
            if (!selected.stream().allMatch(entry -> hasValidPathBindings(
                    manifest, entry.getValue(), false))) {
                return;
            }
            if (isUnionGroup(entries)) {
                var parts = PolymorphicCreateParts.union(manifest, selected, context, false);
                if (parts.isEmpty()) {
                    return;
                }
                var name = methodName(route, routes);
                var endpoint = RestEndpointSettings.resolve(selected.getFirst().getValue(), Create.class);
                var pathVariables = PathVariables.extractFrom(endpoint.path());
                var requestTypeName = capitalize(name) + "Request";
                var requestType = ClassName.get(manifest.packageName() + ".infrastructure.http", requestTypeName);
                builder.addMethod(client.baseCreateMethodForPolymorphic(
                        manifest, selected, name, requestType, pathVariables, context));
                selected.forEach(entry -> client.createMethodsForPolymorphicUnion(
                                manifest, entry, context, name, requestTypeName, pathVariables)
                        .forEach(builder::addMethod));
            } else if (selected.size() == 1
                    && PolymorphicCreateParts.union(manifest, selected, context, false).isPresent()) {
                selected.forEach(entry -> client.createMethodsForPolymorphic(
                        manifest, entry.getKey(), entry.getValue(), context).forEach(builder::addMethod));
            }
        });
    }

    private Map<String, List<RouteEntry>> routes(PolymorphicAggregateManifest manifest, List<Operation> exposed) {
        var routes = new LinkedHashMap<String, List<RouteEntry>>();
        legacyPlugin().groupSubtypesByRequest(manifest).forEach((groupName, entries) -> entries.stream()
                .filter(entry -> isSelected(exposed, Operation.Create.class, entry.getValue()))
                .forEach(entry -> {
                    var endpoint = RestEndpointSettings.resolve(entry.getValue(), Create.class);
                    routes.computeIfAbsent(endpoint.method() + "|" + endpoint.path(), ignored -> new ArrayList<>())
                            .add(new RouteEntry(groupName, entries, entry));
                }));
        return routes;
    }

    private Map<String, List<RouteEntry>> operationRoutes(
            PolymorphicAggregateManifest manifest,
            AggregateOperations aggregate,
            List<Operation> exposed
    ) {
        var groups = new LinkedHashMap<String, List<Map.Entry<AggregateManifest, ExecutableElement>>>();
        var operationsBySubtype = aggregate.operationsOf(Operation.Create.class).stream()
                .filter(operation -> operation.lookupKey().isEmpty())
                .filter(operation -> operation.subtype().isPresent())
                .collect(Collectors.groupingBy(
                        operation -> operation.subtype().orElseThrow(),
                        LinkedHashMap::new,
                        Collectors.toList()));
        manifest.subtypes().forEach(subtype -> {
            var subtypeName = ClassName.get(subtype.packageName(), subtype.simpleName());
            var selected = operationsBySubtype.getOrDefault(subtypeName, List.of()).stream().findFirst();
            if (selected.isEmpty()) {
                return;
            }
            var constructor = (ExecutableElement) selected.orElseThrow().source();
            var groupName = RequestGroups.declared(constructor)
                    .map(name -> "group:" + name)
                    .orElseGet(() -> "operation:" + subtype.qualifiedName());
            groups.computeIfAbsent(groupName, ignored -> new ArrayList<>())
                    .add(Map.entry(subtype, constructor));
        });
        var routes = new LinkedHashMap<String, List<RouteEntry>>();
        groups.forEach((groupName, entries) -> entries.stream()
                .filter(entry -> isSelected(exposed, Operation.Create.class, entry.getValue()))
                .forEach(entry -> {
                    var endpoint = RestEndpointSettings.resolve(entry.getValue(), Create.class);
                    routes.computeIfAbsent(endpoint.method() + "|" + endpoint.path(), ignored -> new ArrayList<>())
                            .add(new RouteEntry(groupName, entries, entry));
                }));
        return routes;
    }

    private static boolean isUnionGroup(List<Map.Entry<AggregateManifest, ExecutableElement>> entries) {
        return entries.size() >= 2 && entries.stream().anyMatch(entry -> !entry.getValue().getParameters().isEmpty());
    }

    private boolean compatible(List<RouteEntry> route, PolymorphicAggregateManifest manifest, boolean report) {
        if (route.stream().map(RouteEntry::groupName).distinct().count() <= 1) {
            return true;
        }
        if (report) {
            context.logError(
                    "Polymorphic REST create operations sharing an endpoint must declare the same "
                            + "@RequestGroup, or use distinct @RestEndpoint routes.", manifest.type().asElement());
        }
        return false;
    }

    private boolean hasValidPathBindings(
            AggregateManifest manifest,
            ExecutableElement operation,
            boolean report
    ) {
        return hasValidPathBindings(manifest.parent(), operation, false, report);
    }

    private boolean hasValidPathBindings(
            PolymorphicAggregateManifest manifest,
            ExecutableElement operation,
            boolean report
    ) {
        return hasValidPathBindings(manifest.parent(), operation, true, report);
    }

    private boolean hasValidPathBindings(
            Optional<VariableManifest> parent,
            ExecutableElement operation,
            boolean allowUnboundPlaceholders,
            boolean report
    ) {
        var endpoint = RestEndpointSettings.resolve(operation, Create.class);
        var parentPathVariable = parent
                .filter(value -> !value.type().parameters().isEmpty())
                .map(ControllerUtil::parentPathVariable);
        return RestPathBindings.validate(
                context, operation, PathVariables.extractFrom(endpoint.path()),
                parentPathVariable.map(Set::of).orElseGet(Set::of), "@Create", allowUnboundPlaceholders, false,
                report);
    }

    private static String methodName(List<RouteEntry> route, Map<String, List<RouteEntry>> routes) {
        var group = route.getFirst().groupName();
        var routeCount = routes.values().stream()
                .filter(entries -> entries.stream().anyMatch(entry -> entry.groupName().equals(group)))
                .count();
        if (routeCount == 1) {
            return "create";
        }
        var simpleName = route.getFirst().entry().getKey().simpleName();
        return "createOn" + simpleName.substring(simpleName.lastIndexOf('.') + 1);
    }

    private static String capitalize(String value) {
        return value.isEmpty() ? value : Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    private record RouteEntry(String groupName, List<Map.Entry<AggregateManifest, ExecutableElement>> group,
                              Map.Entry<AggregateManifest, ExecutableElement> entry) {
    }

    private static boolean isSelected(
            List<Operation> exposed, Class<? extends Operation> kind,
            ExecutableElement source
    ) {
        return exposed.stream().anyMatch(operation -> kind.isInstance(operation) && operation.source().equals(source));
    }

    private CreatePlugin legacyPlugin() {
        return plugin.orElseThrow(() -> new IllegalStateException(
                "The legacy REST plugin is required for manifest-based create generation."));
    }

    private void validateNoDuplicateMappings(List<ExecutableElement> factories) {
        factories.stream()
                .collect(Collectors.groupingBy(factory -> {
                    var endpoint = RestEndpointSettings.resolve(factory, Create.class);
                    return endpoint.method() + "|" + endpoint.path();
                }))
                .values().stream()
                .filter(group -> group.size() > 1)
                .forEach(group -> group.stream().skip(1).forEach(duplicate -> {
                    var endpoint = RestEndpointSettings.resolve(duplicate, Create.class);
                    context.logError(
                            "[@Create] " + duplicate.getSimpleName() + ": multiple @Create methods share the same HTTP method (" + endpoint.method()
                                    + ") and path (" + endpoint.path() + ").\n"
                                    + "Suggested fix: ensure each @Create method has a unique method + path combination.",
                            duplicate);
                }));
    }
}
