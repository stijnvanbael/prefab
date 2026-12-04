package be.appify.prefab.rewrite;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.TypeUtils;

/**
 * Makes unambiguous route-paired create and update operations explicit.
 */
public class MigrateCreateOrUpdate extends org.openrewrite.Recipe {
    private static final String OPERATION = "be.appify.prefab.core.annotations.operation.";
    private static final String ENDPOINT = "be.appify.prefab.core.annotations.rest.RestEndpoint";
    private static final String ENDPOINTS = "be.appify.prefab.core.annotations.rest.RestEndpoints";
    private static final Pattern LEADING_KEY = Pattern.compile("^/\\{(\\w+)}(.*)$");

    @Override
    public String getDisplayName() {
        return "Declare route-paired create-or-update operations";
    }

    @Override
    public String getDescription() {
        return "Adds an explicit create-or-update binding for a uniquely matched literal REST route. "
                + "Ambiguous or non-literal routes require manual migration.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration declaration, ExecutionContext ctx) {
                var type = super.visitClassDeclaration(declaration, ctx);
                var methods = type.getBody().getStatements().stream()
                        .filter(J.MethodDeclaration.class::isInstance)
                        .map(J.MethodDeclaration.class::cast)
                        .toList();
                var updates = methods.stream()
                        .filter(method -> !method.isConstructor() && hasAnnotation(method, OPERATION + "Update"))
                        .toList();
                var statements = new ArrayList<>(type.getBody().getStatements());
                var changed = false;
                for (var constructor : methods) {
                    if (!constructor.isConstructor() || !hasAnnotation(constructor, OPERATION + "Create")
                            || hasAnnotation(constructor, OPERATION + "CreateOrUpdate")) {
                        continue;
                    }
                    var createRoute = route(constructor, type, "Create", "POST");
                    if (createRoute.isEmpty()) {
                        continue;
                    }
                    var matcher = LEADING_KEY.matcher(createRoute.orElseThrow().path());
                    if (!matcher.matches() || !hasParameter(constructor, matcher.group(1))) {
                        continue;
                    }
                    var updateRoutes = updates.stream()
                            .map(update -> new UpdateRoute(update, route(update, type, "Update", "PUT")))
                            .toList();
                    if (updateRoutes.stream().anyMatch(update -> update.route().isEmpty())) {
                        continue;
                    }
                    var matches = updateRoutes.stream()
                            .filter(update -> update.route().filter(route ->
                                    route.method().equals(createRoute.orElseThrow().method())
                                            && route.path().equals(matcher.group(2))).isPresent())
                            .map(UpdateRoute::method)
                            .toList();
                    if (matches.size() != 1) {
                        continue;
                    }
                    var updateName = matches.getFirst().getSimpleName();
                    if (updates.stream().filter(update -> update.getSimpleName().equals(updateName)).count() != 1) {
                        continue;
                    }
                    var source = "@" + OPERATION + "CreateOrUpdate(update = \"" + updateName
                            + "\", lookupKey = \"" + matcher.group(1) + "\")";
                    var cursor = new Cursor(new Cursor(getCursor(), type.getBody()), constructor);
                    J.MethodDeclaration annotated = JavaTemplate.builder(source).build().apply(cursor,
                            constructor.getCoordinates().addAnnotation(Comparator.comparing(J.Annotation::getSimpleName)));
                    statements.set(statements.indexOf(constructor), annotated);
                    changed = true;
                }
                return changed ? type.withBody(type.getBody().withStatements(statements)) : type;
            }

            private boolean hasAnnotation(J.MethodDeclaration method, String name) {
                return method.getLeadingAnnotations().stream()
                        .anyMatch(annotation -> TypeUtils.isOfClassType(annotation.getType(), name)
                                || annotation.getAnnotationType().printTrimmed(getCursor()).equals(name));
            }

            private boolean hasParameter(J.MethodDeclaration method, String name) {
                return method.getParameters().stream()
                        .filter(J.VariableDeclarations.class::isInstance)
                        .map(J.VariableDeclarations.class::cast)
                        .flatMap(variable -> variable.getVariables().stream())
                        .anyMatch(variable -> variable.getSimpleName().equals(name));
            }

            private Optional<Route> route(J.MethodDeclaration method, J.ClassDeclaration owner,
                    String operation, String defaultMethod) {
                var methodEndpoints = endpoints(method.getLeadingAnnotations());
                var ownerEndpoints = endpoints(owner.getLeadingAnnotations());
                if (methodEndpoints.isEmpty() || ownerEndpoints.isEmpty()) {
                    return Optional.empty();
                }
                var override = endpoint(methodEndpoints.orElseThrow(), operation)
                        .or(() -> endpoint(ownerEndpoints.orElseThrow(), operation));
                if (override.isEmpty()) {
                    return Optional.of(new Route(defaultMethod, ""));
                }
                var annotation = override.orElseThrow();
                var methodValue = attribute(annotation, "method");
                var pathValue = attribute(annotation, "path");
                if (hasAttribute(annotation, "method") && methodValue.isEmpty()
                        || hasAttribute(annotation, "path") && pathValue.isEmpty()) {
                    return Optional.empty();
                }
                return Optional.of(new Route(methodValue.filter(value -> !value.isBlank()).orElse(defaultMethod),
                        pathValue.filter(value -> !value.isBlank()).orElse("")));
            }

            private Optional<List<J.Annotation>> endpoints(List<J.Annotation> annotations) {
                var result = new ArrayList<J.Annotation>();
                for (var annotation : annotations) {
                    if (isAnnotation(annotation, ENDPOINT)) {
                        result.add(annotation);
                    } else if (isAnnotation(annotation, ENDPOINTS)) {
                        if (annotation.getArguments() == null || annotation.getArguments().size() != 1) {
                            return Optional.empty();
                        }
                        var argument = annotation.getArguments().getFirst();
                        var value = argument instanceof J.Assignment assignment ? assignment.getAssignment() : argument;
                        if (value instanceof J.NewArray array && array.getInitializer() != null) {
                            for (var element : array.getInitializer()) {
                                if (!(element instanceof J.Annotation endpoint) || !isAnnotation(endpoint, ENDPOINT)) {
                                    return Optional.empty();
                                }
                                result.add(endpoint);
                            }
                        } else if (value instanceof J.Annotation endpoint && isAnnotation(endpoint, ENDPOINT)) {
                            result.add(endpoint);
                        } else {
                            return Optional.empty();
                        }
                    }
                }
                return Optional.of(result);
            }

            private boolean isAnnotation(J.Annotation annotation, String name) {
                return TypeUtils.isOfClassType(annotation.getType(), name)
                        || annotation.getAnnotationType().printTrimmed(getCursor()).equals(name);
            }

            private Optional<J.Annotation> endpoint(List<J.Annotation> annotations, String operation) {
                return annotations.stream()
                        .filter(annotation -> annotation.getArguments() != null
                                && annotation.getArguments().stream().anyMatch(argument ->
                                        argument instanceof J.Assignment assignment
                                                && assignment.getVariable() instanceof J.Identifier identifier
                                                && identifier.getSimpleName().equals("operation")
                                                && assignment.getAssignment().printTrimmed(getCursor())
                                                        .matches("(?:.*\\.)?" + operation + "\\.class")))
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
                        .flatMap(expression -> constant(expression).stream())
                        .findFirst();
            }

            private boolean hasAttribute(J.Annotation annotation, String name) {
                return annotation.getArguments() != null && annotation.getArguments().stream()
                        .anyMatch(argument -> argument instanceof J.Assignment assignment
                                && assignment.getVariable() instanceof J.Identifier identifier
                                && identifier.getSimpleName().equals(name));
            }

            private Optional<String> constant(Expression expression) {
                if (expression instanceof J.Literal literal && literal.getValue() instanceof String value) {
                    return Optional.of(value);
                }
                if (expression instanceof J.FieldAccess field
                        && field.getTarget().getType() != null
                        && TypeUtils.isOfClassType(field.getTarget().getType(),
                                "be.appify.prefab.core.annotations.rest.HttpMethod")) {
                    return Optional.of(field.getSimpleName());
                }
                return Optional.empty();
            }
        };
    }

    private record Route(String method, String path) {
    }

    private record UpdateRoute(J.MethodDeclaration method, Optional<Route> route) {
    }
}
