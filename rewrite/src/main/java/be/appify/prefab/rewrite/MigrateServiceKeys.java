package be.appify.prefab.rewrite;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.SearchResult;

/**
 * Preserves safely identifiable legacy route-derived service arguments.
 */
public class MigrateServiceKeys extends org.openrewrite.Recipe {
    private static final String OPERATION = "be.appify.prefab.core.annotations.operation.";
    private static final Pattern PATH_VARIABLE = Pattern.compile("\\{(\\w+)}");
    private static final Pattern LEADING_KEY = Pattern.compile("^/\\{\\w+}.*");
    private static final String REVIEW = "Review legacy route-derived service keys manually";

    @Override
    public String getDisplayName() {
        return "Declare legacy service keys";
    }

    @Override
    public String getDescription() {
        return "Adds explicit service keys for safely resolved standalone string route parameters and marks "
                + "ambiguous cases for manual review.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration declaration, ExecutionContext ctx) {
                var method = super.visitMethodDeclaration(declaration, ctx);
                var owner = getCursor().firstEnclosing(J.ClassDeclaration.class);
                if (owner == null) {
                    return method;
                }
                var kind = hasAnnotation(method, "Create") ? "Create"
                        : hasAnnotation(method, "Update") ? "Update" : "";
                if (kind.isEmpty()) {
                    return method;
                }
                var route = LegacyRestRoutes.resolve(method, owner, kind, getCursor());
                if (route.isEmpty()) {
                    return SearchResult.found(method, REVIEW + ": route is unresolved");
                }
                var names = new HashSet<String>();
                var matcher = PATH_VARIABLE.matcher(route.orElseThrow().path());
                while (matcher.find()) {
                    names.add(matcher.group(1));
                }
                var candidates = method.getParameters().stream()
                        .filter(J.VariableDeclarations.class::isInstance)
                        .map(J.VariableDeclarations.class::cast)
                        .filter(parameter -> parameter.getVariables().stream()
                                .anyMatch(variable -> names.contains(variable.getSimpleName())))
                        .toList();
                if (candidates.isEmpty()) {
                    return method;
                }
                if (kind.equals("Create") && hasAnnotation(method, "RequestGroup")) {
                    return method;
                }
                if ((owner.getImplements() != null && !owner.getImplements().isEmpty()) || owner.getExtends() != null
                        || owner.printTrimmed(getCursor()).matches("(?s).*@(?:[\\w$]+\\.)*Parent\\b.*")
                        || hasPotentialUpsert(owner)) {
                    return SearchResult.found(method, REVIEW + ": parent, polymorphic, or upsert binding");
                }
                if (candidates.stream().anyMatch(parameter -> parameter.getVariables().size() != 1
                        || !TypeUtils.isString(parameter.getType())
                        || Set.of("aggregate", "request").contains(parameter.getVariables().getFirst().getSimpleName()))) {
                    return SearchResult.found(method, REVIEW + ": unsupported or reserved parameter");
                }
                var parameters = new ArrayList<>(method.getParameters());
                for (var candidate : candidates) {
                    if (candidate.getLeadingAnnotations().stream()
                            .anyMatch(annotation -> isAnnotation(annotation, "ServiceKey"))) {
                        continue;
                    }
                    var cursor = new Cursor(getCursor(), candidate);
                    J.VariableDeclarations updated = JavaTemplate.builder("@" + OPERATION + "ServiceKey")
                            .build().apply(cursor, candidate.getCoordinates()
                                    .addAnnotation(Comparator.comparing(J.Annotation::getSimpleName)));
                    parameters.set(parameters.indexOf(candidate), updated);
                }
                return method.withParameters(parameters);
            }

            private boolean hasPotentialUpsert(J.ClassDeclaration owner) {
                var methods = owner.getBody().getStatements().stream()
                        .filter(J.MethodDeclaration.class::isInstance)
                        .map(J.MethodDeclaration.class::cast)
                        .toList();
                if (methods.stream().anyMatch(method -> hasAnnotation(method, "CreateOrUpdate"))) {
                    return true;
                }
                if (methods.stream().noneMatch(method -> hasAnnotation(method, "Update"))) {
                    return false;
                }
                return methods.stream().filter(J.MethodDeclaration::isConstructor)
                        .filter(method -> hasAnnotation(method, "Create"))
                        .map(method -> LegacyRestRoutes.resolve(method, owner, "Create", getCursor()))
                        .anyMatch(route -> route.isEmpty() || route.filter(value -> value.method().equals("PUT")
                                && LEADING_KEY.matcher(value.path()).matches()).isPresent());
            }

            private boolean hasAnnotation(J.MethodDeclaration method, String name) {
                return method.getLeadingAnnotations().stream().anyMatch(annotation -> isAnnotation(annotation, name));
            }

            private boolean isAnnotation(J.Annotation annotation, String name) {
                return TypeUtils.isOfClassType(annotation.getType(), OPERATION + name)
                        || annotation.getAnnotationType().printTrimmed(getCursor()).equals(OPERATION + name);
            }
        };
    }
}
