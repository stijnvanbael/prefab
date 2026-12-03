package be.appify.prefab.rewrite;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.Statement;
import org.openrewrite.java.tree.TypeUtils;

/**
 * Preserves legacy route-derived polymorphic request unions as explicit request groups.
 */
public class MigrateRequestGroups extends org.openrewrite.Recipe {
    private static final String OPERATION = "be.appify.prefab.core.annotations.operation.";
    private static final String REST_ENDPOINT = "be.appify.prefab.core.annotations.rest.RestEndpoint";
    private static final String REST_ENDPOINTS = "be.appify.prefab.core.annotations.rest.RestEndpoints";
    private static final String REQUEST_GROUP = "be.appify.prefab.core.annotations.operation.RequestGroup";

    @Override
    public String getDisplayName() {
        return "Declare polymorphic request groups";
    }

    @Override
    public String getDescription() {
        return "Adds explicit request groups to nested polymorphic operations with identical literal REST routes. "
                + "External subtype declarations, unresolved routes, and multiple unions require manual migration.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration declaration, ExecutionContext ctx) {
                var type = super.visitClassDeclaration(declaration, ctx);
                var subtypes = type.getBody().getStatements().stream()
                        .filter(J.ClassDeclaration.class::isInstance)
                        .map(J.ClassDeclaration.class::cast)
                        .filter(subtype -> implementsRoot(subtype, type))
                        .toList();
                if (subtypes.size() < 2) {
                    return type;
                }

                var operations = subtypes.stream()
                        .flatMap(subtype -> operations(subtype).stream())
                        .toList();
                var additions = new LinkedHashMap<J.MethodDeclaration, String>();
                for (var operationKind : List.of("Create", "Update")) {
                    var candidates = operations.stream()
                            .filter(operation -> operation.kind().equals(operationKind))
                            .toList();
                    if (candidates.size() < 2) {
                        continue;
                    }
                    var byOperationName = operationKind.equals("Create")
                            ? Map.of("", candidates)
                            : candidates.stream().collect(Collectors.groupingBy(
                                    Operation::operationName, LinkedHashMap::new, Collectors.toList()));
                    for (var operationGroup : byOperationName.entrySet()) {
                        var groupCandidates = operationGroup.getValue();
                        if (groupCandidates.size() < 2
                                || groupCandidates.stream().anyMatch(operation -> operation.route().isEmpty())) {
                            continue;
                        }
                        var byRoute = groupCandidates.stream().collect(Collectors.groupingBy(
                                Operation::unionKey, LinkedHashMap::new, Collectors.toList()));
                        var unionGroups = byRoute.values().stream().filter(group -> group.size() > 1).toList();
                        if (unionGroups.size() != 1) {
                            continue;
                        }
                        var group = unionGroups.getFirst();
                        var declaredNames = group.stream()
                                .flatMap(operation -> operation.groupName().stream())
                                .distinct()
                                .toList();
                        if (declaredNames.size() > 1) {
                            continue;
                        }
                        var groupName = declaredNames.stream().findFirst()
                                .orElseGet(() -> operationKind.equals("Create")
                                        ? "legacy-create"
                                        : "legacy-update-" + operationGroup.getKey());
                        for (var operation : group) {
                            if (operation.groupName().isEmpty()) {
                                additions.put(operation.method(), groupName);
                            }
                        }
                    }
                }
                if (additions.isEmpty()) {
                    return type;
                }
                var updatedSubtypes = new ArrayList<Statement>();
                for (var statement : type.getBody().getStatements()) {
                    if (!(statement instanceof J.ClassDeclaration subtype)) {
                        updatedSubtypes.add(statement);
                        continue;
                    }
                    var updatedMethods = new ArrayList<Statement>();
                    for (var nestedStatement : subtype.getBody().getStatements()) {
                        if (nestedStatement instanceof J.MethodDeclaration method
                                && additions.containsKey(method)) {
                            var cursor = new Cursor(new Cursor(new Cursor(new Cursor(
                                    getCursor(), type.getBody()), subtype), subtype.getBody()), method);
                            updatedMethods.add(JavaTemplate.builder("@" + REQUEST_GROUP + "("
                                            + stringLiteral(additions.get(method)) + ")")
                                    .build()
                                    .apply(cursor, method.getCoordinates()
                                                    .addAnnotation(Comparator.comparing(J.Annotation::getSimpleName))));
                        } else {
                            updatedMethods.add(nestedStatement);
                        }
                    }
                    updatedSubtypes.add(subtype.withBody(
                            subtype.getBody().withStatements(updatedMethods)));
                }
                return type.withBody(type.getBody().withStatements(updatedSubtypes));
            }

            private boolean implementsRoot(J.ClassDeclaration subtype, J.ClassDeclaration root) {
                var rootName = root.getSimpleName();
                return subtype.getImplements().stream()
                        .anyMatch(implemented -> implemented.printTrimmed(getCursor()).endsWith(rootName));
            }

            private List<Operation> operations(J.ClassDeclaration subtype) {
                return subtype.getBody().getStatements().stream()
                        .filter(J.MethodDeclaration.class::isInstance)
                        .map(J.MethodDeclaration.class::cast)
                        .filter(method -> hasOperation(method, "Create") || hasOperation(method, "Update"))
                        .map(method -> operation(method, subtype))
                        .toList();
            }

            private Operation operation(J.MethodDeclaration method, J.ClassDeclaration subtype) {
                var kind = hasOperation(method, "Create") ? "Create" : "Update";
                var operationName = kind.equals("Update") ? method.getSimpleName() : "";
                var route = route(method, subtype, kind);
                var group = method.getLeadingAnnotations().stream()
                        .filter(annotation -> isAnnotation(annotation, REQUEST_GROUP))
                        .map(this::stringValue)
                        .flatMap(Optional::stream)
                        .findFirst();
                return new Operation(method, subtype, kind, operationName, route, group);
            }

            private Optional<Route> route(J.MethodDeclaration method, J.ClassDeclaration subtype, String kind) {
                var defaultMethod = kind.equals("Create") ? "POST" : "PUT";
                var methodEndpoint = endpoint(method.getLeadingAnnotations(), kind);
                if (methodEndpoint.isPresent()) {
                    return route(methodEndpoint.orElseThrow(), defaultMethod);
                }
                if (hasEndpointForKind(method.getLeadingAnnotations(), kind)) {
                    return Optional.empty();
                }
                var typeEndpoint = endpoint(subtype.getLeadingAnnotations(), kind);
                if (typeEndpoint.isPresent()) {
                    return route(typeEndpoint.orElseThrow(), defaultMethod);
                }
                return hasEndpointForKind(subtype.getLeadingAnnotations(), kind)
                        ? Optional.empty()
                        : Optional.of(new Route(defaultMethod, ""));
            }

            private boolean hasEndpointForKind(List<J.Annotation> annotations, String kind) {
                for (var annotation : annotations) {
                    if (isAnnotation(annotation, REST_ENDPOINT)) {
                        if (operationType(annotation).filter(kind::equals).isPresent()
                                || operationType(annotation).isEmpty()) {
                            return true;
                        }
                    } else if (isAnnotation(annotation, REST_ENDPOINTS)) {
                        var endpoints = endpoints(annotation);
                        if (endpoints.isEmpty() || endpoints.orElseThrow().stream()
                                .anyMatch(endpoint -> operationType(endpoint)
                                        .map(kind::equals)
                                        .orElse(true))) {
                            return true;
                        }
                    }
                }
                return false;
            }

            private Optional<Route> route(J.Annotation endpoint, String defaultMethod) {
                var method = attribute(endpoint, "method");
                var path = attribute(endpoint, "path");
                if (method.isEmpty() && hasAttribute(endpoint, "method")
                        || path.isEmpty() && hasAttribute(endpoint, "path")) {
                    return Optional.empty();
                }
                return Optional.of(new Route(
                        method.filter(value -> !value.isBlank()).orElse(defaultMethod),
                        path.filter(value -> !value.isBlank()).orElse("")));
            }

            private Optional<J.Annotation> endpoint(List<J.Annotation> annotations, String kind) {
                var matches = new ArrayList<J.Annotation>();
                for (var annotation : annotations) {
                    if (isAnnotation(annotation, REST_ENDPOINT)
                            && operationType(annotation).filter(kind::equals).isPresent()) {
                        matches.add(annotation);
                    } else if (isAnnotation(annotation, REST_ENDPOINTS)) {
                        var endpoints = endpoints(annotation);
                        if (endpoints.isEmpty()) {
                            return Optional.empty();
                        }
                        endpoints.orElseThrow().stream()
                                .filter(candidate -> operationType(candidate).filter(kind::equals).isPresent())
                                .forEach(matches::add);
                    }
                }
                return matches.size() == 1 ? Optional.of(matches.getFirst()) : Optional.empty();
            }

            private Optional<List<J.Annotation>> endpoints(J.Annotation container) {
                if (container.getArguments() == null || container.getArguments().size() != 1) {
                    return Optional.empty();
                }
                var argument = container.getArguments().getFirst();
                var value = argument instanceof J.Assignment assignment ? assignment.getAssignment() : argument;
                if (value instanceof J.NewArray array && array.getInitializer() != null
                        && array.getInitializer().stream().allMatch(element ->
                                element instanceof J.Annotation annotation && isAnnotation(annotation, REST_ENDPOINT))) {
                    return Optional.of(array.getInitializer().stream()
                            .map(J.Annotation.class::cast)
                            .toList());
                }
                if (value instanceof J.Annotation annotation && isAnnotation(annotation, REST_ENDPOINT)) {
                    return Optional.of(List.of(annotation));
                }
                return Optional.empty();
            }

            private Optional<String> operationType(J.Annotation annotation) {
                return annotation.getArguments() == null ? Optional.empty() : annotation.getArguments().stream()
                        .filter(J.Assignment.class::isInstance)
                        .map(J.Assignment.class::cast)
                        .filter(assignment -> assignment.getVariable() instanceof J.Identifier identifier
                                && identifier.getSimpleName().equals("operation"))
                        .map(J.Assignment::getAssignment)
                        .map(expression -> expression.printTrimmed(getCursor()))
                        .filter(value -> value.matches("(?:(?:.*\\.)?Create|(?:.*\\.)?Update)\\.class"))
                        .map(value -> value.substring(0, value.length() - ".class".length()))
                        .map(value -> value.substring(value.lastIndexOf('.') + 1))
                        .filter(kind -> kind.equals("Create") || kind.equals("Update"))
                        .findFirst();
            }

            private Optional<String> attribute(J.Annotation annotation, String name) {
                if (annotation.getArguments() == null) {
                    return Optional.empty();
                }
                return annotation.getArguments().stream()
                        .filter(J.Assignment.class::isInstance)
                        .map(J.Assignment.class::cast)
                        .filter(assignment -> assignment.getVariable() instanceof J.Identifier identifier
                                && identifier.getSimpleName().equals(name))
                        .map(J.Assignment::getAssignment)
                        .flatMap(expression -> stringValue(expression).stream())
                        .findFirst();
            }

            private boolean hasAttribute(J.Annotation annotation, String name) {
                return annotation.getArguments() != null && annotation.getArguments().stream()
                        .anyMatch(argument -> argument instanceof J.Assignment assignment
                                && assignment.getVariable() instanceof J.Identifier identifier
                                && identifier.getSimpleName().equals(name));
            }

            private Optional<String> stringValue(J.Annotation annotation) {
                if (annotation.getArguments() == null || annotation.getArguments().isEmpty()) {
                    return Optional.empty();
                }
                var argument = annotation.getArguments().getFirst();
                return stringValue(argument instanceof J.Assignment assignment
                        ? assignment.getAssignment() : argument);
            }

            private Optional<String> stringValue(Expression expression) {
                if (expression instanceof J.Literal literal && literal.getValue() instanceof String value) {
                    return Optional.of(value);
                }
                return Optional.empty();
            }

            private String stringLiteral(String value) {
                return "\"" + value.replace("\\", "\\\\")
                        .replace("\"", "\\\"")
                        .replace("\r", "\\r")
                        .replace("\n", "\\n")
                        .replace("\t", "\\t")
                        .replace("\b", "\\b")
                        .replace("\f", "\\f") + "\"";
            }

            private boolean hasOperation(J.MethodDeclaration method, String name) {
                return method.getLeadingAnnotations().stream()
                        .anyMatch(annotation -> isAnnotation(annotation, OPERATION + name));
            }

            private boolean isAnnotation(J.Annotation annotation, String name) {
                return TypeUtils.isOfClassType(annotation.getType(), name)
                        || annotation.getAnnotationType().printTrimmed(getCursor()).equals(name)
                        || annotation.getAnnotationType().printTrimmed(getCursor()).equals(simpleName(name));
            }

            private String simpleName(String name) {
                return name.substring(name.lastIndexOf('.') + 1);
            }
        };
    }

    private record Route(String method, String path) {
    }

    private record Operation(
            J.MethodDeclaration method,
            J.ClassDeclaration subtype,
            String kind,
            String operationName,
            Optional<Route> route,
            Optional<String> groupName
    ) {
        private String unionKey() {
            var value = route.orElseThrow();
            return kind + ":" + operationName + ":" + value.method() + ":" + value.path();
        }
    }
}
