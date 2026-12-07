package be.appify.prefab.rewrite;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Optional;
import java.util.regex.Pattern;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.TypeUtils;

/**
 * Makes unambiguous route-paired create and update operations explicit.
 */
public class MigrateCreateOrUpdate extends org.openrewrite.Recipe {
    private static final String OPERATION = "be.appify.prefab.core.annotations.operation.";
    private static final String CREATE_OR_UPDATE = OPERATION + "CreateOrUpdate";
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
                    var createRoute = LegacyRestRoutes.resolve(constructor, type, "Create", getCursor());
                    if (createRoute.isEmpty()) {
                        continue;
                    }
                    var matcher = LEADING_KEY.matcher(createRoute.orElseThrow().path());
                    if (!matcher.matches() || !hasParameter(constructor, matcher.group(1))) {
                        continue;
                    }
                    var updateRoutes = updates.stream()
                            .map(update -> new UpdateRoute(update,
                                    LegacyRestRoutes.resolve(update, type, "Update", getCursor())))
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
                    var arguments = "(update = \"" + updateName + "\", lookupKey = \"" + matcher.group(1) + "\")";
                    var cursor = new Cursor(new Cursor(getCursor(), type.getBody()), constructor);
                    J.MethodDeclaration annotated = AnnotationTemplates
                            .of(CREATE_OR_UPDATE, "String update(); String lookupKey();", arguments)
                            .apply(cursor, constructor.getCoordinates()
                                    .addAnnotation(Comparator.comparing(J.Annotation::getSimpleName)));
                    statements.set(statements.indexOf(constructor), annotated);
                    changed = true;
                }
                if (changed) {
                    maybeAddImport(CREATE_OR_UPDATE);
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

        };
    }

    private record UpdateRoute(J.MethodDeclaration method, Optional<LegacyRestRoutes.Route> route) {
    }
}
