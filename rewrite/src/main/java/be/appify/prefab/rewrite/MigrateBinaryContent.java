package be.appify.prefab.rewrite;

import org.openrewrite.ExecutionContext;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.RemoveImport;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;

/**
 * Migrates code that used the {@code java.io.File} content of {@code Binary} to {@code BinaryContent}.
 *
 * <ul>
 *     <li>{@code new Binary(name, contentType, file)} becomes {@code Binary.of(name, contentType, file.toPath())}</li>
 *     <li>{@code binary.data().length()} becomes {@code binary.size()}</li>
 *     <li>{@code new FileInputStream(binary.data())} becomes {@code binary.openStream()}</li>
 * </ul>
 *
 * <p>Other uses of the former {@code File} (a path, {@code toPath()}, deleting it) have no equivalent and are left for
 * a hand edit.
 */
public class MigrateBinaryContent extends org.openrewrite.Recipe {
    private static final String BINARY = "be.appify.prefab.core.domain.Binary";
    private static final MethodMatcher CONSTRUCTOR =
            new MethodMatcher(BINARY + " <constructor>(String, String, java.io.File)");
    private static final MethodMatcher DATA = new MethodMatcher(BINARY + " data()");
    private static final MethodMatcher FILE_LENGTH = new MethodMatcher("java.io.File length()");
    private static final MethodMatcher FILE_INPUT_STREAM =
            new MethodMatcher("java.io.FileInputStream <constructor>(java.io.File)");
    /** The new API, for templates: the application's classpath still has the previous release while the recipe runs. */
    private static final String BINARY_STUB = """
            package be.appify.prefab.core.domain;
            public record Binary(String name, String contentType, BinaryContent data) {
                public static Binary of(String name, String contentType, java.nio.file.Path content) { return null; }
                public long size() { return 0; }
                public java.io.InputStream openStream() throws java.io.IOException { return null; }
            }
            """;
    private static final String CONTENT_STUB = """
            package be.appify.prefab.core.domain;
            public final class BinaryContent {}
            """;

    @Override
    public String getDisplayName() {
        return "Use `BinaryContent` instead of the `File` of `Binary`";
    }

    @Override
    public String getDescription() {
        return "`Binary.data()` returns `BinaryContent` instead of `java.io.File`. Rewrites the `Binary` constructor "
                + "that takes a file to `Binary.of(..., file.toPath())`, `data().length()` to `size()` and "
                + "`new FileInputStream(binary.data())` to `binary.openStream()`.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<>() {
            @Override
            public J visitCompilationUnit(J.CompilationUnit unit, ExecutionContext ctx) {
                var visited = (J.CompilationUnit) super.visitCompilationUnit(unit, ctx);
                if (visited != unit && !mentionsFileInputStream(visited)) {
                    // A `var` keeps the attributed FileInputStream type, so maybeRemoveImport would keep the import
                    doAfterVisit(new RemoveImport<>("java.io.FileInputStream", true));
                }
                return visited;
            }

            @Override
            public J visitNewClass(J.NewClass newClass, ExecutionContext ctx) {
                var visited = (J.NewClass) super.visitNewClass(newClass, ctx);
                if (CONSTRUCTOR.matches(visited)) {
                    var arguments = visited.getArguments();
                    return template("Binary.of(#{any(String)}, #{any(String)}, #{any(java.io.File)}.toPath())")
                            .apply(getCursor(), visited.getCoordinates().replace(),
                                    arguments.get(0), arguments.get(1), arguments.get(2));
                }
                if (FILE_INPUT_STREAM.matches(visited) && isBinaryData(visited.getArguments().getFirst())) {
                    var binary = ((J.MethodInvocation) visited.getArguments().getFirst()).getSelect();
                    return template("#{any(be.appify.prefab.core.domain.Binary)}.openStream()")
                            .apply(getCursor(), visited.getCoordinates().replace(), binary);
                }
                return visited;
            }

            @Override
            public J visitMethodInvocation(J.MethodInvocation invocation, ExecutionContext ctx) {
                var visited = (J.MethodInvocation) super.visitMethodInvocation(invocation, ctx);
                if (FILE_LENGTH.matches(visited) && isBinaryData(visited.getSelect())) {
                    var binary = ((J.MethodInvocation) visited.getSelect()).getSelect();
                    return template("#{any(be.appify.prefab.core.domain.Binary)}.size()")
                            .apply(getCursor(), visited.getCoordinates().replace(), binary);
                }
                return visited;
            }
        };
    }

    private static boolean mentionsFileInputStream(J.CompilationUnit unit) {
        var classes = unit.getClasses().stream().map(J::printTrimmed).toList();
        return classes.stream().anyMatch(source -> source.contains("FileInputStream"));
    }

    private static boolean isBinaryData(Expression expression) {
        return expression instanceof J.MethodInvocation invocation
                && DATA.matches(invocation)
                && invocation.getSelect() != null;
    }

    private static JavaTemplate template(String code) {
        return JavaTemplate.builder(code)
                .imports(BINARY)
                .javaParser(JavaParser.fromJavaVersion().dependsOn(BINARY_STUB, CONTENT_STUB))
                .build();
    }
}
