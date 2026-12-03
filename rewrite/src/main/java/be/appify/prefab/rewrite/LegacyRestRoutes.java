package be.appify.prefab.rewrite;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.openrewrite.Cursor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.TypeUtils;

/** Resolves literal endpoint overrides conservatively for migration recipes. */
final class LegacyRestRoutes {
    private static final String ENDPOINT = "be.appify.prefab.core.annotations.rest.RestEndpoint";
    private static final String ENDPOINTS = "be.appify.prefab.core.annotations.rest.RestEndpoints";
    private static final String HTTP_METHOD = "be.appify.prefab.core.annotations.rest.HttpMethod";

    private LegacyRestRoutes() {
    }

    static Optional<Route> resolve(J.MethodDeclaration method, J.ClassDeclaration owner,
            String operation, Cursor cursor) {
        var methodEndpoints = endpoints(method.getLeadingAnnotations(), cursor);
        var ownerEndpoints = endpoints(owner.getLeadingAnnotations(), cursor);
        if (methodEndpoints.isEmpty() || ownerEndpoints.isEmpty()) {
            return Optional.empty();
        }
        var local = matching(methodEndpoints.orElseThrow(), operation, cursor);
        var inherited = matching(ownerEndpoints.orElseThrow(), operation, cursor);
        if (local.isEmpty() || inherited.isEmpty()) {
            return Optional.empty();
        }
        var endpoints = local.orElseThrow().isEmpty() ? inherited.orElseThrow() : local.orElseThrow();
        if (endpoints.size() > 1) {
            return Optional.empty();
        }
        var defaultMethod = operation.equals("Create") ? "POST" : "PUT";
        if (endpoints.isEmpty()) {
            return Optional.of(new Route(defaultMethod, ""));
        }
        var endpoint = endpoints.getFirst();
        var methodValue = attribute(endpoint, "method");
        var path = attribute(endpoint, "path");
        if (hasAttribute(endpoint, "method") && methodValue.isEmpty()
                || hasAttribute(endpoint, "path") && path.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Route(methodValue.filter(value -> !value.isBlank()).orElse(defaultMethod),
                path.filter(value -> !value.isBlank()).orElse("")));
    }

    private static Optional<List<J.Annotation>> endpoints(List<J.Annotation> annotations, Cursor cursor) {
        var result = new ArrayList<J.Annotation>();
        for (var annotation : annotations) {
            if (isAnnotation(annotation, ENDPOINT, cursor)) {
                result.add(annotation);
            } else if (isAnnotation(annotation, ENDPOINTS, cursor)) {
                if (annotation.getArguments() == null || annotation.getArguments().size() != 1) {
                    return Optional.empty();
                }
                var argument = annotation.getArguments().getFirst();
                var value = argument instanceof J.Assignment assignment ? assignment.getAssignment() : argument;
                var nested = value instanceof J.NewArray array && array.getInitializer() != null
                        ? array.getInitializer() : List.of(value);
                for (var element : nested) {
                    if (!(element instanceof J.Annotation endpoint) || !isAnnotation(endpoint, ENDPOINT, cursor)) {
                        return Optional.empty();
                    }
                    result.add(endpoint);
                }
            }
        }
        return Optional.of(result);
    }

    private static Optional<List<J.Annotation>> matching(List<J.Annotation> endpoints, String operation, Cursor cursor) {
        var matches = new ArrayList<J.Annotation>();
        for (var endpoint : endpoints) {
            var value = assigned(endpoint, "operation");
            if (value.isEmpty()) {
                return Optional.empty();
            }
            var printed = value.orElseThrow().printTrimmed(cursor);
            if (!printed.matches("(?:[\\w$]+\\.)*[\\w$]+\\.class")) {
                return Optional.empty();
            }
            if (printed.matches("(?:.*\\.)?" + operation + "\\.class")) {
                matches.add(endpoint);
            }
        }
        return Optional.of(matches);
    }

    private static Optional<String> attribute(J.Annotation annotation, String name) {
        return assigned(annotation, name).flatMap(expression -> {
            if (expression instanceof J.Literal literal && literal.getValue() instanceof String value) {
                return Optional.of(value);
            }
            if (expression instanceof J.FieldAccess field
                    && TypeUtils.isOfClassType(field.getTarget().getType(), HTTP_METHOD)) {
                return Optional.of(field.getSimpleName());
            }
            return Optional.empty();
        });
    }

    private static boolean hasAttribute(J.Annotation annotation, String name) {
        return assigned(annotation, name).isPresent();
    }

    private static Optional<Expression> assigned(J.Annotation annotation, String name) {
        if (annotation.getArguments() == null) {
            return Optional.empty();
        }
        return annotation.getArguments().stream()
                .filter(J.Assignment.class::isInstance)
                .map(J.Assignment.class::cast)
                .filter(assignment -> assignment.getVariable() instanceof J.Identifier identifier
                        && identifier.getSimpleName().equals(name))
                .map(J.Assignment::getAssignment)
                .findFirst();
    }

    private static boolean isAnnotation(J.Annotation annotation, String name, Cursor cursor) {
        return TypeUtils.isOfClassType(annotation.getType(), name)
                || annotation.getAnnotationType().printTrimmed(cursor).equals(name);
    }

    record Route(String method, String path) {
    }
}
