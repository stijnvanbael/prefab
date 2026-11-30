package be.appify.prefab.processor.rest;

import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.frontend.ExposedOperations;
import be.appify.prefab.processor.frontend.FrontendPlugin;
import be.appify.prefab.processor.frontend.FrontendPolicy;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The REST frontend: Spring MVC controllers and test clients for the operations that select {@link Frontend#REST} or
 * that nothing selects (the REST default policy is {@link FrontendPolicy#ALL_PUBLIC}).
 *
 * <p>The controllers and test clients are still written by the REST operation plugins ({@code CreatePlugin},
 * {@code GetByIdPlugin}, ...), which honour the same selection; this plugin declares the frontend's id and policy and
 * contributes the "REST endpoints" section of the agent context. Extracting REST into an optional module is TASK-412.
 */
public class RestFrontendPlugin implements FrontendPlugin {
    private PrefabContext context;

    /** Creates a new instance of RestFrontendPlugin. */
    public RestFrontendPlugin() {
    }

    @Override
    public void initContext(PrefabContext context) {
        this.context = context;
    }

    @Override
    public String id() {
        return Frontend.REST;
    }

    @Override
    public FrontendPolicy defaultPolicy() {
        return FrontendPolicy.ALL_PUBLIC;
    }

    @Override
    public Optional<String> agentContextSection(List<ExposedOperations> aggregates) {
        var selection = context.frontends().selectionOf(this);
        var out = new StringBuilder("## REST endpoints\n\n");
        aggregates.stream()
                .sorted(Comparator.comparing(exposed -> exposed.aggregate().aggregate().canonicalName()))
                .forEach(exposed -> {
                    var aggregate = exposed.aggregate();
                    out.append("### %s\n\n".formatted(aggregate.simpleName()));
                    if (aggregate.isPolymorphic()) {
                        out.append("- Base path: `%s`\n\n".formatted(RestEndpoints.basePath(aggregate)));
                        return;
                    }
                    RestEndpoints.of(aggregate, selection).stream()
                            .map(endpoint -> "`%s %s` (%s)".formatted(
                                    endpoint.method(), endpoint.path(), endpoint.description()))
                            .sorted()
                            .distinct()
                            .forEach(line -> out.append("- ").append(line).append('\n'));
                    out.append('\n');
                });
        return Optional.of(out.toString());
    }
}
