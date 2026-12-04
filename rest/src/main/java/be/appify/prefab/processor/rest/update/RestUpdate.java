package be.appify.prefab.processor.rest.update;

import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.operation.OperationField;
import be.appify.prefab.processor.operation.ParameterRole;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;

import static org.apache.commons.lang3.StringUtils.uncapitalize;

/**
 * REST contributions for selected update operations.
 */
public final class RestUpdate {
    private final PrefabContext context;
    private final Optional<UpdatePlugin> plugin;
    private final UpdateControllerWriter controller = new UpdateControllerWriter();
    private final UpdateTestClientWriter client = new UpdateTestClientWriter();

    /**
     * Creates the contributor using the shared update bindings.
     */
    public RestUpdate(PrefabContext context, UpdatePlugin plugin) {
        this.context = context;
        this.plugin = Optional.of(plugin);
    }

    /**
     * Creates the contributor for regular operations selected from the frontend-neutral operation model.
     */
    public RestUpdate(PrefabContext context) {
        this.context = context;
        this.plugin = Optional.empty();
    }

    /**
     * Adds controller methods for selected regular updates.
     */
    public void writeController(AggregateManifest manifest, List<Operation> exposed, TypeSpec.Builder builder) {
        selectedUpdates(manifest, exposed).forEach(update ->
        {
            if (hasValidPathBindings(manifest, update, true)) {
                builder.addMethod(controller.updateMethod(manifest, update, context));
            }
        });
    }

    /** Adds regular update controller methods selected from the frontend-neutral operation model. */
    public void writeController(
            AggregateManifest manifest,
            AggregateOperations aggregate,
            List<Operation> exposed,
            TypeSpec.Builder builder
    ) {
        selectedUpdates(manifest, aggregate, exposed).forEach(update -> {
            if (hasValidPathBindings(manifest, update, true)) {
                builder.addMethod(controller.updateMethod(manifest, update, context));
            }
        });
    }

    /**
     * Adds test-client methods for selected regular updates.
     */
    public void writeClient(AggregateManifest manifest, List<Operation> exposed, TypeSpec.Builder builder) {
        selectedUpdates(manifest, exposed).forEach(update ->
        {
            if (hasValidPathBindings(manifest, update, false)) {
                client.updateMethods(manifest, update, context).forEach(builder::addMethod);
            }
        });
    }

    /** Adds regular update test-client methods selected from the frontend-neutral operation model. */
    public void writeClient(
            AggregateManifest manifest,
            AggregateOperations aggregate,
            List<Operation> exposed,
            TypeSpec.Builder builder
    ) {
        selectedUpdates(manifest, aggregate, exposed).forEach(update -> {
            if (hasValidPathBindings(manifest, update, false)) {
                client.updateMethods(manifest, update, context).forEach(builder::addMethod);
            }
        });
    }

    /**
     * Adds controller methods for selected polymorphic updates.
     */
    public void writeController(
            PolymorphicAggregateManifest manifest, List<Operation> exposed,
            TypeSpec.Builder builder
    ) {
        writeController(manifest, routes(manifest, exposed), builder);
    }

    /** Adds polymorphic update methods grouped from the frontend-neutral operation model. */
    public void writeController(
            PolymorphicAggregateManifest manifest,
            AggregateOperations aggregate,
            List<Operation> exposed,
            TypeSpec.Builder builder
    ) {
        writeController(manifest, operationRoutes(manifest, aggregate, exposed), builder);
    }

    private void writeController(
            PolymorphicAggregateManifest manifest,
            Map<String, List<RouteEntry>> routes,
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
                var parts = PolymorphicUpdateParts.union(manifest, selected, context, true);
                if (parts.isEmpty()) {
                    return;
                }
                var name = methodName(route, routes);
                var requestType = new PolymorphicRestRequestWriter(context).writeUpdate(
                        manifest, capitalize(name) + "Request",
                        selected.getFirst().getValue().operationName(), entries);
                if (UnionSecurity.validate(
                        context, (TypeElement) manifest.type().asElement(),
                        selected.stream().map(entry -> entry.getValue().security()).toList())) {
                    builder.addMethod(controller.updateDispatchMethodForPolymorphic(
                            manifest, selected, selected.size() != entries.size(), name, requestType, context,
                            parts.orElseThrow(), false));
                    if (!parts.orElseThrow().isEmpty()) {
                        builder.addMethod(controller.updateDispatchMethodForPolymorphic(
                                manifest, selected, selected.size() != entries.size(), name + "Multipart",
                                requestType, context, parts.orElseThrow(), true));
                    }
                }
            } else if (selected.size() > 1) {
                context.logError(
                        "Polymorphic REST update operations without a request body cannot share "
                                + "an endpoint. Assign a distinct @RestEndpoint route to each exposed variant.",
                        manifest.type().asElement());
            } else {
                if (PolymorphicUpdateParts.union(manifest, selected, context, true).isPresent()) {
                    selected.forEach(entry -> builder.addMethod(controller.updateMethodForPolymorphic(
                            manifest, entry.getKey(), entry.getValue(), context)));
                }
            }
        });
    }

    /**
     * Adds test-client methods for selected polymorphic updates.
     */
    public void writeClient(PolymorphicAggregateManifest manifest, List<Operation> exposed, TypeSpec.Builder builder) {
        writeClient(manifest, routes(manifest, exposed), builder);
    }

    /** Adds polymorphic update-client methods grouped from the frontend-neutral operation model. */
    public void writeClient(
            PolymorphicAggregateManifest manifest,
            AggregateOperations aggregate,
            List<Operation> exposed,
            TypeSpec.Builder builder
    ) {
        writeClient(manifest, operationRoutes(manifest, aggregate, exposed), builder);
    }

    private void writeClient(
            PolymorphicAggregateManifest manifest,
            Map<String, List<RouteEntry>> routes,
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
                if (PolymorphicUpdateParts.union(manifest, selected, context, false).isEmpty()) {
                    return;
                }
                var name = methodName(route, routes);
                var requestTypeName = capitalize(name) + "Request";
                var requestType = ClassName.get(manifest.packageName() + ".infrastructure.http", requestTypeName);
                var pathVariables = List.copyOf(PathVariables.extractFrom(selected.getFirst().getValue().path()));
                builder.addMethod(client.baseUpdateMethodForPolymorphic(
                        manifest, selected, name, requestType, pathVariables, context));
                selected.forEach(entry -> client.updateMethodsForPolymorphicUnion(
                                manifest, entry, context, name, requestTypeName, pathVariables)
                        .forEach(builder::addMethod));
            } else if (selected.size() == 1
                    && PolymorphicUpdateParts.union(manifest, selected, context, false).isPresent()) {
                selected.forEach(entry -> client.updateMethodsForPolymorphic(
                        manifest, entry.getKey(), entry.getValue(), context).forEach(builder::addMethod));
            }
        });
    }

    private List<UpdateManifest> selectedUpdates(AggregateManifest manifest, List<Operation> exposed) {
        return legacyPlugin().updateMethodsOf(manifest).stream()
                .filter(update -> isSelected(update, Optional.empty(), exposed))
                .toList();
    }

    private List<UpdateManifest> selectedUpdates(
            AggregateManifest manifest,
            AggregateOperations aggregate,
            List<Operation> exposed
    ) {
        return aggregate.operations().stream()
                .filter(exposed::contains)
                .filter(operation -> operation instanceof Operation.Update || operation instanceof Operation.AsyncUpdate)
                .map(operation -> updateManifest(manifest, operation))
                .toList();
    }

    private UpdateManifest updateManifest(AggregateManifest manifest, Operation operation) {
        return updateManifest(manifest, operation, operation.service().method());
    }

    private UpdateManifest updateManifest(
            AggregateManifest manifest,
            Operation operation,
            String operationName
    ) {
        var element = (ExecutableElement) operation.source();
        var parameters = element.getParameters().stream()
                .map(parameter -> VariableManifest.of(parameter, context.processingEnvironment()))
                .toList();
        var serviceKeys = operation.service().parametersWith(ParameterRole.KEY).stream()
                .map(parameter -> parameter.name())
                .collect(Collectors.toSet());
        var inputFields = operation.input().fields().stream()
                .map(OperationField::name)
                .collect(Collectors.toSet());
        var requestParameters = parameters.stream()
                .filter(parameter -> inputFields.contains(parameter.name()))
                .toList();
        var pathParameters = parameters.stream()
                .filter(parameter -> serviceKeys.contains(parameter.name()))
                .toList();
        var endpoint = RestEndpointSettings.resolve(element, Update.class);
        var annotation = Objects.requireNonNull(element.getAnnotation(Update.class),
                "The operation model must originate from an @Update method");
        return new UpdateManifest(
                operationName,
                parameters,
                requestParameters,
                pathParameters,
                List.of(),
                List.of(),
                element.getReturnType().toString().equals("void"),
                operation instanceof Operation.AsyncUpdate,
                endpoint.method(),
                endpoint.path(),
                annotation.security(),
                element);
    }

    private static List<Map.Entry<AggregateManifest, UpdateManifest>> selectedUpdates(
            List<Map.Entry<AggregateManifest, UpdateManifest>> entries, List<Operation> exposed) {
        return entries.stream()
                .filter(entry -> isSelected(
                        entry.getValue(),
                        Optional.of(ClassName.get(entry.getKey().packageName(), entry.getKey().simpleName())), exposed))
                .toList();
    }

    private static boolean isSelected(UpdateManifest update, Optional<ClassName> subtype, List<Operation> exposed) {
        return exposed.stream().anyMatch(operation -> operation.source().equals(update.element())
                && switch (operation) {
            case Operation.Update selected -> selected.subtype().equals(subtype);
            case Operation.AsyncUpdate selected -> selected.subtype().equals(subtype);
            default -> false;
        });
    }

    private Map<String, List<RouteEntry>> routes(PolymorphicAggregateManifest manifest, List<Operation> exposed) {
        var routes = new LinkedHashMap<String, List<RouteEntry>>();
        legacyPlugin().groupSubtypesByRequest(manifest).forEach((name, entries) ->
                selectedUpdates(entries, exposed).forEach(entry ->
                        routes.computeIfAbsent(updateRoute(entry.getValue()), ignored -> new ArrayList<>())
                                .add(new RouteEntry(name, entries, entry))));
        return routes;
    }

    private Map<String, List<RouteEntry>> operationRoutes(
            PolymorphicAggregateManifest manifest,
            AggregateOperations aggregate,
            List<Operation> exposed
    ) {
        var subtypesByName = manifest.subtypes().stream().collect(Collectors.toMap(
                subtype -> ClassName.get(subtype.packageName(), subtype.simpleName()),
                subtype -> subtype,
                (first, ignored) -> first,
                LinkedHashMap::new));
        var groups = new LinkedHashMap<String, List<Map.Entry<AggregateManifest, UpdateManifest>>>();
        aggregate.operations().stream()
                .filter(operation -> operation instanceof Operation.Update
                        || operation instanceof Operation.AsyncUpdate)
                .forEach(operation -> {
                    var subtypeName = switch (operation) {
                        case Operation.Update update -> update.subtype().orElseThrow(() ->
                                new IllegalStateException("A polymorphic update operation must declare its subtype."));
                        case Operation.AsyncUpdate update -> update.subtype().orElseThrow(() ->
                                new IllegalStateException("A polymorphic update operation must declare its subtype."));
                        default -> throw new IllegalStateException(
                                "Only update operations can be grouped for polymorphic REST routes.");
                    };
                    var subtype = subtypesByName.get(subtypeName);
                    if (subtype == null) {
                        throw new IllegalStateException(
                                "No polymorphic subtype manifest exists for " + subtypeName + ".");
                    }
                    var operationName = switch (operation) {
                        case Operation.Update update -> update.command();
                        case Operation.AsyncUpdate update -> update.command();
                        default -> throw new IllegalStateException(
                                "Only update operations can be grouped for polymorphic REST routes.");
                    };
                    var update = updateManifest(subtype, operation, operationName);
                    var groupName = RequestGroups.declared(update.element())
                            .map(name -> "group:" + name + "|" + update.operationName())
                            .orElseGet(() -> "operation:" + subtype.qualifiedName() + "|" + update.element());
                    groups.computeIfAbsent(groupName, ignored -> new ArrayList<>())
                            .add(Map.entry(subtype, update));
                });
        var routes = new LinkedHashMap<String, List<RouteEntry>>();
        groups.forEach((name, entries) -> selectedUpdates(entries, exposed).forEach(entry ->
                routes.computeIfAbsent(updateRoute(entry.getValue()), ignored -> new ArrayList<>())
                        .add(new RouteEntry(name, entries, entry))));
        return routes;
    }

    private static boolean isUnionGroup(List<Map.Entry<AggregateManifest, UpdateManifest>> entries) {
        return entries.size() >= 2
                && entries.stream().anyMatch(entry -> !entry.getValue().requestParameters().isEmpty());
    }

    private boolean compatible(List<RouteEntry> route, PolymorphicAggregateManifest manifest, boolean report) {
        if (route.stream().map(RouteEntry::groupName).distinct().count() <= 1) {
            return true;
        }
        if (report) {
            var differingNames = route.stream().map(entry -> entry.entry().getValue().operationName())
                    .distinct().count() > 1;
            context.logError(
                    differingNames
                            ? "Polymorphic REST update operations with different names cannot share an endpoint. "
                            + "Assign a distinct @RestEndpoint route to each operation."
                            : "Polymorphic REST update operations sharing an endpoint must declare the same "
                            + "@RequestGroup, or use distinct @RestEndpoint routes.",
                    manifest.type().asElement());
        }
        return false;
    }

    private boolean hasValidPathBindings(AggregateManifest manifest, UpdateManifest update, boolean report) {
        return hasValidPathBindings(manifest.parent(), update, false, report);
    }

    private boolean hasValidPathBindings(
            PolymorphicAggregateManifest manifest,
            UpdateManifest update,
            boolean report
    ) {
        return hasValidPathBindings(manifest.parent(), update, true, report);
    }

    private boolean hasValidPathBindings(
            Optional<VariableManifest> parent,
            UpdateManifest update,
            boolean allowUnboundPlaceholders,
            boolean report
    ) {
        var reserved = new LinkedHashSet<String>();
        reserved.add("id");
        parent.filter(value -> !value.type().parameters().isEmpty())
                .map(ControllerUtil::parentPathVariable)
                .ifPresent(reserved::add);
        return RestPathBindings.validate(
                context, update.element(), PathVariables.extractFrom(update.path()),
                Set.copyOf(reserved), "@Update", allowUnboundPlaceholders, false, report);
    }

    private static String methodName(List<RouteEntry> route, Map<String, List<RouteEntry>> routes) {
        var first = route.getFirst();
        var name = uncapitalize(first.entry().getValue().operationName());
        var count = routes.values().stream()
                .filter(entries -> entries.stream().anyMatch(entry -> entry.groupName().equals(first.groupName())))
                .count();
        if (count == 1) {
            return name;
        }
        var simpleName = first.entry().getKey().simpleName();
        return name + "On" + simpleName.substring(simpleName.lastIndexOf('.') + 1);
    }

    private record RouteEntry(String groupName, List<Map.Entry<AggregateManifest, UpdateManifest>> group,
                              Map.Entry<AggregateManifest, UpdateManifest> entry) {
    }

    private static String updateRoute(UpdateManifest update) {
        return update.method() + "|" + update.path();
    }

    private static String capitalize(String value) {
        return value.isEmpty() ? value : Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    private UpdatePlugin legacyPlugin() {
        return plugin.orElseThrow(() -> new IllegalStateException(
                "The legacy REST plugin is required for manifest-based update generation."));
    }
}
