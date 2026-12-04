package be.appify.prefab.processor.thymeleaf;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.CaseUtil;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.frontend.FrontendPlugin;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import com.palantir.javapoet.ClassName;

import javax.lang.model.element.ElementKind;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Finds where other aggregates have their detail screen, so that references and child aggregates can link to it.
 * Only aggregates whose detail screen this frontend exposes and that are not children of another aggregate qualify:
 * a child's detail screen needs the path of its parent.
 */
final class ScreenTargets {
    static final String ROOT = "/ui";

    private final PrefabContext context;
    private final FrontendPlugin frontend;
    private final Map<String, Optional<String>> detailPaths = new HashMap<>();

    ScreenTargets(PrefabContext context, FrontendPlugin frontend) {
        this.context = context;
        this.frontend = frontend;
    }

    /**
     * The route of the collection, such as {@code /ui/categories}, when the aggregate has a detail screen.
     */
    Optional<String> detailPath(ClassName type) {
        return detailPaths.computeIfAbsent(type.canonicalName(), ignored -> resolve(type));
    }

    /**
     * The access expression of the detail operation, when the frontend exposes the detail screen.
     */
    Optional<String> detailAccess(ClassName type) {
        var environment = context.processingEnvironment();
        var element = environment.getElementUtils().getTypeElement(type.canonicalName());
        if (element == null || element.getKind() != ElementKind.CLASS && element.getKind() != ElementKind.RECORD
                || element.getAnnotation(Aggregate.class) == null || element.getAnnotation(GetById.class) == null) {
            return Optional.empty();
        }
        var aggregate = AggregateOperations.of(AggregateManifest.from(element, environment));
        var selection = context.frontends().selectionOf(frontend);
        return aggregate.operationsOf(Operation.GetById.class).stream()
                .filter(operation -> selection.exposes(operation, aggregate.frontends()))
                .map(operation -> operation.access().expression())
                .findFirst();
    }

    static String rootPath(String plural) {
        return ROOT + "/" + CaseUtil.toKebabCase(plural);
    }

    private Optional<String> resolve(ClassName type) {
        var environment = context.processingEnvironment();
        var element = environment.getElementUtils().getTypeElement(type.canonicalName());
        if (element == null || element.getKind() != ElementKind.CLASS && element.getKind() != ElementKind.RECORD
                || element.getAnnotation(Aggregate.class) == null || element.getAnnotation(GetById.class) == null) {
            return Optional.empty();
        }
        var manifest = AggregateManifest.from(element, environment);
        if (manifest.parent().isPresent()) {
            return Optional.empty();
        }
        var aggregate = AggregateOperations.of(manifest);
        var selection = context.frontends().selectionOf(frontend);
        var exposed = aggregate.operationsOf(Operation.GetById.class).stream()
                .anyMatch(operation -> selection.exposes(operation, aggregate.frontends()));
        return exposed ? Optional.of(rootPath(aggregate.plural())) : Optional.empty();
    }
}
