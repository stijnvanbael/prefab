package be.appify.prefab.processor.handwritten;

import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.frontend.ExposedOperations;
import be.appify.prefab.processor.rest.RestEndpoints;
import java.util.List;
import javax.lang.model.element.TypeElement;

/**
 * Reports hand-written Spring MVC handlers that map a method and path Prefab already exposes for an aggregate.
 *
 * <p>A controller that adds endpoints Prefab does not generate is fine, and so is a controller that takes over the
 * generated controller through the documented source-file override (same simple name as the generated one).
 */
public final class HandWrittenControllerCheck {
    private final HandWrittenFindings findings;
    /** Creates the REST controller check for this compilation. */
    public HandWrittenControllerCheck(PrefabContext context) {
        this.findings = HandWrittenFindings.of(context, HandWrittenFindings.Severity.ERROR);
    }

    /** Checks handwritten types against the REST endpoints of the supplied aggregates. */
    public void check(List<TypeElement> handWrittenTypes, List<ExposedOperations> exposed) {
        var aggregates = exposed.stream()
                .map(entry -> new RestAggregate(entry.aggregate().simpleName(), entry.aggregate().packageName(),
                        RestEndpoints.of(entry)))
                .toList();
        handWrittenTypes.stream()
                .filter(HttpMappings::isController)
                .filter(controller -> !Annotations.isSuppressed(controller))
                .forEach(controller -> check(controller, aggregates));
    }

    private void check(TypeElement controller, List<RestAggregate> aggregates) {
        var mappings = HttpMappings.of(controller);
        aggregates.stream()
                .filter(aggregate -> !isOverride(controller, aggregate))
                .forEach(aggregate -> aggregate.endpoints().forEach(endpoint -> mappings.stream()
                        .filter(mapping -> mapping.matches(endpoint.method(), endpoint.path()))
                        .filter(mapping -> !Annotations.isSuppressed(mapping.handler()))
                        .forEach(mapping -> report(mapping, aggregate, endpoint))));
    }

    private static boolean isOverride(TypeElement controller, RestAggregate aggregate) {
        return controller.getSimpleName().contentEquals(aggregate.simpleName() + "Controller")
                && controller.getQualifiedName().toString().startsWith(aggregate.packageName() + ".");
    }

    private void report(
            HttpMappings.Mapping mapping,
            RestAggregate aggregate,
            RestEndpoints.Endpoint endpoint
    ) {
        findings.report(mapping.handler(),
                "this hand-written handler maps %s %s, which Prefab already exposes for aggregate %s (%s)"
                        .formatted(endpoint.method(), endpoint.path(), aggregate.simpleName(), endpoint.description()),
                ("remove the handler and use the generated %sController. To change what the endpoint does, adapt the"
                        + " aggregate (its @Create/@Update/@Delete methods and fields); to take over the whole"
                        + " controller, create %s.infrastructure.http.%sController yourself (the source-file override,"
                        + " see 'Overriding a Generated Class'). To keep a legacy handler during a migration, add"
                        + " @SuppressWarnings(\"%s\")")
                        .formatted(aggregate.simpleName(), aggregate.packageName(), aggregate.simpleName(),
                                Annotations.SUPPRESSION));
    }

    private record RestAggregate(String simpleName, String packageName, List<RestEndpoints.Endpoint> endpoints) {
    }
}
