package be.appify.prefab.rewrite;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import org.openrewrite.ExecutionContext;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.TextComment;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.SearchResult;

/**
 * Flags legacy route-derived service arguments that the processor cannot infer from the route, and ambiguous
 * polymorphic groups.
 *
 * <p>A standalone {@code String} parameter named like a route placeholder needs no annotation: the processor treats
 * it as a service key. Every other case keeps its legacy meaning only with an explicit {@code @ServiceKey}, so it is
 * marked for review.
 */
public class MigrateServiceKeys extends org.openrewrite.Recipe {
    private static final String OPERATION = "be.appify.prefab.core.annotations.operation.";
    private static final Pattern PATH_VARIABLE = Pattern.compile("\\{(\\w+)}");
    private static final Pattern LEADING_KEY = Pattern.compile("^/\\{\\w+}.*");
    private static final String REVIEW = "Review legacy route-derived service keys manually";

    @Override
    public String getDisplayName() {
        return "Review legacy service keys";
    }

    @Override
    public String getDescription() {
        return "Marks route-derived service keys and polymorphic groups that cannot be inferred from the route "
                + "for manual review. Standalone string route parameters need no change.";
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
                    return review(method, "route is unresolved");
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
                    return isPotentialPolymorphic(owner) && !hasAnnotation(method, "RequestGroup")
                            ? mark(method, "Review legacy polymorphic request grouping manually")
                            : method;
                }
                if (kind.equals("Create") && hasAnnotation(method, "RequestGroup")) {
                    return method;
                }
                if (isPotentialPolymorphic(owner)
                        || owner.printTrimmed(getCursor()).matches("(?s).*@(?:[\\w$]+\\.)*Parent\\b.*")
                        || hasPotentialUpsert(owner)) {
                    return review(method, "parent, polymorphic, or upsert binding");
                }
                if (candidates.stream().anyMatch(parameter -> parameter.getVariables().size() != 1
                        || !TypeUtils.isString(parameter.getType())
                        || Set.of("aggregate", "request").contains(parameter.getVariables().getFirst().getSimpleName()))) {
                    return review(method, "unsupported or reserved parameter");
                }
                // The processor infers these keys from the route, so the source needs no @ServiceKey
                return method;
            }

            private boolean isPotentialPolymorphic(J.ClassDeclaration owner) {
                return (owner.getImplements() != null && !owner.getImplements().isEmpty())
                        || owner.getExtends() != null;
            }

            private J.MethodDeclaration review(J.MethodDeclaration method, String reason) {
                return mark(method, REVIEW + ": " + reason);
            }

            private J.MethodDeclaration mark(J.MethodDeclaration method, String message) {
                var alreadyMarked = method.getPrefix().getComments().stream()
                        .filter(TextComment.class::isInstance)
                        .map(TextComment.class::cast)
                        .anyMatch(comment -> comment.isMultiline()
                                && comment.getText().equals("~~(" + message + ")~~>"));
                return alreadyMarked ? method : SearchResult.found(method, message);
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
