package be.appify.prefab.rewrite;

import java.util.Map;
import java.util.Set;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

/**
 * Replaces the deprecated {@code @Event(serialization = Serialization.X)} attribute with
 * {@code @Event(format = XFormat.class)}.
 *
 * <p>{@code Serialization.JSON} maps to {@code JsonFormat} and {@code Serialization.AVRO} to {@code AvroFormat},
 * preserving the behavior of releases that supported the removed attribute.
 */
public class MigrateEventSerialization extends Recipe {
    private static final String EVENT = "be.appify.prefab.core.annotations.Event";
    private static final String SERIALIZATION = EVENT + ".Serialization";
    private static final Map<String, String> FORMATS = Map.of(
            "JSON", "be.appify.prefab.core.format.JsonFormat",
            "AVRO", "be.appify.prefab.avro.format.AvroFormat");
    private static final Set<String> STUBS = Set.of(
            "package be.appify.prefab.core.format; public class JsonFormat {}",
            "package be.appify.prefab.avro.format; public class AvroFormat {}");

    @Override
    public String getDisplayName() {
        return "Replace `@Event(serialization = ...)` with `@Event(format = ...)`";
    }

    @Override
    public String getDescription() {
        return "The `serialization` attribute of `@Event` was removed. `Serialization.JSON` becomes "
                + "`format = JsonFormat.class` and `Serialization.AVRO` becomes `format = AvroFormat.class`.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.Annotation visitAnnotation(J.Annotation annotation, ExecutionContext ctx) {
                var visited = super.visitAnnotation(annotation, ctx);
                if (!TypeUtils.isOfClassType(visited.getType(), EVENT) || visited.getArguments() == null) {
                    return visited;
                }
                return visited.withArguments(visited.getArguments().stream()
                        .map(argument -> migrate(argument, ctx))
                        .toList());
            }

            private Expression migrate(Expression argument, ExecutionContext ctx) {
                if (!(argument instanceof J.Assignment assignment)
                        || !(assignment.getVariable() instanceof J.Identifier name)
                        || !"serialization".equals(name.getSimpleName())) {
                    return argument;
                }
                var format = format(assignment.getAssignment());
                if (format == null) {
                    return argument;
                }
                var simpleName = format.substring(format.lastIndexOf('.') + 1);
                var replacement = JavaTemplate.builder(simpleName + ".class")
                        .imports(format)
                        .javaParser(JavaParser.fromJavaVersion().dependsOn(STUBS.toArray(String[]::new)))
                        .build()
                        .<J.FieldAccess>apply(
                                new Cursor(new Cursor(getCursor(), assignment), assignment.getAssignment()),
                                assignment.getAssignment().getCoordinates().replace());
                maybeAddImport(format);
                maybeRemoveImport(SERIALIZATION);
                maybeRemoveImport(SERIALIZATION + "." + enumConstant(assignment.getAssignment()));
                return assignment
                        .withVariable(name.withSimpleName("format").withType(null).withFieldType(null))
                        .withAssignment(replacement)
                        .withType(replacement.getType());
            }

            private String format(Expression value) {
                var constant = enumConstant(value);
                return constant == null ? null : FORMATS.get(constant);
            }

            private String enumConstant(Expression value) {
                var type = value.getType();
                if (!(type instanceof JavaType.FullyQualified owner)
                        || !SERIALIZATION.equals(owner.getFullyQualifiedName().replace('$', '.'))) {
                    return null;
                }
                return switch (value) {
                    case J.Identifier identifier -> identifier.getSimpleName();
                    case J.FieldAccess access -> access.getSimpleName();
                    default -> null;
                };
            }
        };
    }
}
