package be.appify.prefab.rewrite;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.openrewrite.ExecutionContext;
import org.openrewrite.ScanningRecipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.ChangeType;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;

/**
 * Renames the generated {@code {Aggregate}SseRegistry} (package {@code ...infrastructure.http}) to the generated
 * {@code {Aggregate}StreamPublisher} (package {@code ...application}) in every file that imports it.
 *
 * <p>The recipe only renames the type. The registry kept one emitter per aggregate and was addressed with Spring MVC
 * types; the publisher is transport-neutral and takes a {@code StreamMessage}, so code that calls the registry's methods
 * still needs a hand edit.
 */
public class MigrateSseRegistry extends ScanningRecipe<Set<String>> {
    private static final Pattern REGISTRY =
            Pattern.compile("(?<base>.+)\\.infrastructure\\.http\\.(?<aggregate>\\w+)SseRegistry");

    @Override
    public String getDisplayName() {
        return "Rename generated `{Aggregate}SseRegistry` to `{Aggregate}StreamPublisher`";
    }

    @Override
    public String getDescription() {
        return "The generated `{Aggregate}SseRegistry` in `infrastructure.http` is replaced by the generated "
                + "`{Aggregate}StreamPublisher` in `application`. Only the type is renamed.";
    }

    @Override
    public Set<String> getInitialValue(ExecutionContext ctx) {
        return ConcurrentHashMap.newKeySet();
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(Set<String> registries) {
        return new JavaIsoVisitor<>() {
            @Override
            public J.Import visitImport(J.Import anImport, ExecutionContext ctx) {
                if (!anImport.isStatic()) {
                    addIfRegistry(anImport.getTypeName(), registries);
                }
                return anImport;
            }

            @Override
            public J.Identifier visitIdentifier(J.Identifier identifier, ExecutionContext ctx) {
                // Covers wildcard imports and fully qualified references, which have no explicit import.
                if (identifier.getType() instanceof JavaType.FullyQualified type) {
                    addIfRegistry(type.getFullyQualifiedName(), registries);
                }
                return super.visitIdentifier(identifier, ctx);
            }
        };
    }

    private static void addIfRegistry(String typeName, Set<String> registries) {
        if (REGISTRY.matcher(typeName).matches()) {
            registries.add(typeName);
        }
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Set<String> registries) {
        return new JavaIsoVisitor<>() {
            @Override
            public J.CompilationUnit visitCompilationUnit(J.CompilationUnit unit, ExecutionContext ctx) {
                registries.stream().sorted().forEach(registry -> {
                    var matcher = REGISTRY.matcher(registry);
                    if (matcher.matches()) {
                        var publisher = matcher.group("base") + ".application." + matcher.group("aggregate")
                                + "StreamPublisher";
                        doAfterVisit(new ChangeType(registry, publisher, true).getVisitor());
                    }
                });
                return unit;
            }
        };
    }
}
