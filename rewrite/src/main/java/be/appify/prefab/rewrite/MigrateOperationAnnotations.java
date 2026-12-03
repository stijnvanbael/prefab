package be.appify.prefab.rewrite;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.ChangeType;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.TypeUtils;

/**
 * Moves shared operation annotations to {@code ...annotations.operation} and separates explicit REST route overrides.
 */
public class MigrateOperationAnnotations extends org.openrewrite.Recipe {
    private static final String OLD_PACKAGE = "be.appify.prefab.core.annotations.rest.";
    private static final String NEW_PACKAGE = "be.appify.prefab.core.annotations.operation.";
    private static final String REST_ENDPOINT = "be.appify.prefab.core.annotations.rest.RestEndpoint";
    private static final Map<String, String> OPERATION_TYPES = Map.ofEntries(
            Map.entry("Autocomplete", "Autocomplete"),
            Map.entry("AutocompleteQuery", "AutocompleteQuery"),
            Map.entry("Create", "Create"),
            Map.entry("Delete", "Delete"),
            Map.entry("Download", "Download"),
            Map.entry("Filter", "Filter"),
            Map.entry("Filters", "Filters"),
            Map.entry("GetById", "GetById"),
            Map.entry("GetList", "GetList"),
            Map.entry("MatchStrategy", "MatchStrategy"),
            Map.entry("Parent", "Parent"),
            Map.entry("ScanMode", "ScanMode"),
            Map.entry("Security", "Security"),
            Map.entry("SortOrder", "SortOrder"),
            Map.entry("Streaming", "Streaming"),
            Map.entry("Update", "Update"),
            Map.entry("ViewOf", "ViewOf"));
    private static final Map<String, String> ROUTE_ATTRIBUTES = Map.of(
            "Create", "method,path",
            "Delete", "method,path",
            "GetById", "method,path",
            "GetList", "method,path",
            "Update", "method,path",
            "Streaming", "path",
            "Autocomplete", "path");

    @Override
    public String getDisplayName() {
        return "Move operation annotations to the operation package";
    }

    @Override
    public String getDescription() {
        return "Moves shared operation annotations from `core.annotations.rest` to `core.annotations.operation` "
                + "and converts explicit method/path attributes to repeatable `@RestEndpoint` metadata.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.CompilationUnit visitCompilationUnit(J.CompilationUnit unit, ExecutionContext ctx) {
                OPERATION_TYPES.forEach((simpleName, newName) -> doAfterVisit(new ChangeType(
                        OLD_PACKAGE + simpleName, NEW_PACKAGE + newName, true).getVisitor()));
                return super.visitCompilationUnit(unit, ctx);
            }

            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration declaration, ExecutionContext ctx) {
                return migrate(super.visitClassDeclaration(declaration, ctx),
                        J.ClassDeclaration::withLeadingAnnotations,
                        value -> value.getCoordinates().addAnnotation(Comparator.comparing(J.Annotation::getSimpleName)),
                        ctx);
            }

            @Override
            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration declaration, ExecutionContext ctx) {
                return migrate(super.visitMethodDeclaration(declaration, ctx),
                        J.MethodDeclaration::withLeadingAnnotations,
                        value -> value.getCoordinates().addAnnotation(Comparator.comparing(J.Annotation::getSimpleName)),
                        ctx);
            }

            @Override
            public J.VariableDeclarations visitVariableDeclarations(
                    J.VariableDeclarations declarations,
                    ExecutionContext ctx
            ) {
                return migrate(super.visitVariableDeclarations(declarations, ctx),
                        J.VariableDeclarations::withLeadingAnnotations,
                        value -> value.getCoordinates().addAnnotation(Comparator.comparing(J.Annotation::getSimpleName)),
                        ctx);
            }

            private <T extends J> T migrate(
                    T declaration,
                    AnnotationSetter<T> setter,
                    Coordinates<T> coordinates,
                    ExecutionContext ctx
            ) {
                var annotations = new ArrayList<>(declaration instanceof J.ClassDeclaration type
                        ? type.getLeadingAnnotations()
                        : declaration instanceof J.MethodDeclaration method
                                ? method.getLeadingAnnotations()
                                : ((J.VariableDeclarations) declaration).getLeadingAnnotations());
                var additions = new ArrayList<RouteOverride>();
                for (var annotation : annotations) {
                    var operation = operationName(annotation);
                    if (operation == null) {
                        continue;
                    }
                    var attributes = ROUTE_ATTRIBUTES.get(operation);
                    if (attributes == null || annotation.getArguments() == null) {
                        continue;
                    }
                    var routeAttributes = List.of(attributes.split(","));
                    var method = new ArrayList<Expression>();
                    var path = new ArrayList<Expression>();
                    var remaining = new ArrayList<Expression>();
                    for (var argument : annotation.getArguments()) {
                        if (argument instanceof J.Assignment assignment
                                && assignment.getVariable() instanceof J.Identifier identifier
                                && routeAttributes.contains(identifier.getSimpleName())) {
                            if (identifier.getSimpleName().equals("method")) {
                                method.add(assignment.getAssignment());
                            } else {
                                path.add(assignment.getAssignment());
                            }
                        } else {
                            remaining.add(argument);
                        }
                    }
                    if (!method.isEmpty() || !path.isEmpty()) {
                        additions.add(new RouteOverride(
                                NEW_PACKAGE + operation,
                                method.stream().findFirst(),
                                path.stream().findFirst()));
                        annotations.set(annotations.indexOf(annotation), annotation.withArguments(
                                remaining.isEmpty() ? null : remaining));
                    }
                }

                if (additions.isEmpty()) {
                    return declaration;
                }
                var updated = setter.set(declaration, annotations);
                for (var route : additions) {
                    updated = addRouteOverride(updated, coordinates, route);
                }
                return updated;
            }

            private <T extends J> T addRouteOverride(
                    T declaration,
                    Coordinates<T> coordinates,
                    RouteOverride route
            ) {
                var attributes = new ArrayList<String>();
                attributes.add("operation = " + route.operationType() + ".class");
                route.method().ifPresent(value -> attributes.add("method = " + value.printTrimmed(getCursor())));
                route.path().ifPresent(value -> attributes.add("path = " + value.printTrimmed(getCursor())));
                var source = "@" + REST_ENDPOINT + "(" + String.join(", ", attributes) + ")";
                var template = JavaTemplate.builder(source).build();
                return template.apply(new Cursor(getCursor().getParent(), declaration), coordinates.of(declaration));
            }

            private String operationName(J.Annotation annotation) {
                for (var name : OPERATION_TYPES.keySet()) {
                    if (TypeUtils.isOfClassType(annotation.getType(), OLD_PACKAGE + name)
                            || TypeUtils.isOfClassType(annotation.getType(), NEW_PACKAGE + name)) {
                        return name;
                    }
                }
                return null;
            }
        };
    }

    @FunctionalInterface
    private interface AnnotationSetter<T extends J> {
        T set(T declaration, List<J.Annotation> annotations);
    }

    @FunctionalInterface
    private interface Coordinates<T extends J> {
        org.openrewrite.java.tree.JavaCoordinates of(T declaration);
    }

    private record RouteOverride(String operationType, java.util.Optional<Expression> method,
            java.util.Optional<Expression> path) {
    }
}
