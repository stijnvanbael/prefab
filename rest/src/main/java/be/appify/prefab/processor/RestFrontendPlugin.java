package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.processor.frontend.ExposedOperations;
import be.appify.prefab.processor.frontend.ExposedRoute;
import be.appify.prefab.processor.frontend.FrontendPlugin;
import be.appify.prefab.processor.frontend.FrontendPolicy;
import be.appify.prefab.processor.handwritten.HandWrittenControllerCheck;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.operation.ViewOperations;
import be.appify.prefab.processor.rest.RestEndpoints;
import be.appify.prefab.processor.rest.binary.RestBinary;
import com.palantir.javapoet.ParameterSpec;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import javax.lang.model.element.TypeElement;

/** Generates the Spring MVC adapter for the operations exposed through the REST frontend. */
public class RestFrontendPlugin implements FrontendPlugin {
    private PrefabContext context;
    private final Set<String> writtenConformanceTests = new HashSet<>();

    /** Creates a new REST frontend plugin. */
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
    public void writeFrontend(AggregateOperations aggregate, List<Operation> exposed) {
        var source = (TypeElement) aggregate.source();
        if (aggregate.isPolymorphic()) {
            var manifest = PolymorphicAggregateManifest.of(source, context.processingEnvironment());
            new HttpWriter(context).writePolymorphicHttpLayer(manifest, aggregate, exposed);
        } else {
            var manifest = AggregateManifest.from(source, context.processingEnvironment());
            new HttpWriter(context).writeHttpLayer(manifest, aggregate, exposed);
        }
        var metadata = new OpenApiMetadataWriter(context);
        if (metadata.available()) {
            metadata.writeAggregate(aggregate, exposed);
        }
    }

    @Override
    public void writeFrontend(ViewOperations view, List<Operation> exposed) {
        new RestViewReaderWriter(context).write(view, exposed);
        new RestViewCommandWriter(context).write(view, exposed);
        var metadata = new OpenApiMetadataWriter(context);
        if (metadata.available() && exposed.stream().anyMatch(Operation.ViewQuery.class::isInstance)) {
            metadata.writeView(view);
        }
    }

    @Override
    public void writeTestSupport(AggregateOperations aggregate, List<Operation> exposed) {
        if (aggregate.isPolymorphic()) {
            new TestClientWriter(context).writePolymorphicTestSupport(aggregate, exposed);
        } else {
            new TestClientWriter(context).writeTestSupport(aggregate, exposed);
        }
    }

    @Override
    public void checkHandWrittenTypes(List<TypeElement> types, List<ExposedOperations> aggregates) {
        new HandWrittenControllerCheck(context).check(types, aggregates);
    }

    @Override
    public void writeConformanceTests(List<ExposedOperations> aggregates) {
        new RestSecurityConformanceWriter(context, writtenConformanceTests).write(aggregates);
    }

    @Override
    public List<ExposedRoute> routes(List<ExposedOperations> aggregates) {
        return aggregates.stream()
                .flatMap(exposed -> RestEndpoints.of(exposed).stream())
                .map(endpoint -> new ExposedRoute(endpoint.operation(), endpoint.method(), endpoint.path()))
                .toList();
    }

    @Override
    public Optional<ParameterSpec> requestMethodParameter(VariableManifest parameter) {
        return RestBinary.requestMethodParameter(parameter);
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
