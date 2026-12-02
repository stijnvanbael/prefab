package be.appify.prefab.processor.frontend;

import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.operation.ViewOperations;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * A frontend for tests: records everything the processor hands to a frontend. {@link #modelOf(String)} also exposes
 * the complete operation model of every aggregate, including operations that no frontend exposes.
 */
public class CapturingFrontend implements FrontendPlugin {
    private final String id;
    private final FrontendPolicy policy;
    private final Map<String, AggregateOperations> models = new LinkedHashMap<>();
    private final Map<String, List<Operation>> exposed = new LinkedHashMap<>();
    private final Map<String, List<Operation>> testSupport = new LinkedHashMap<>();
    private final List<ViewOperations> views = new ArrayList<>();
    private final Map<String, List<Operation>> exposedViews = new LinkedHashMap<>();

    /**
     * Creates a capturing frontend.
     *
     * @param id     the frontend id
     * @param policy the default policy
     */
    public CapturingFrontend(String id, FrontendPolicy policy) {
        this.id = id;
        this.policy = policy;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public FrontendPolicy defaultPolicy() {
        return policy;
    }

    @Override
    public void writeGlobalFiles(List<AggregateManifest> manifests, List<PolymorphicAggregateManifest> polymorphic) {
        Stream.concat(manifests.stream().map(AggregateOperations::of), polymorphic.stream().map(AggregateOperations::of))
                .forEach(model -> models.put(model.simpleName(), model));
    }

    @Override
    public void writeFrontend(AggregateOperations aggregate, List<Operation> operations) {
        exposed.put(aggregate.simpleName(), operations);
    }

    @Override
    public void writeTestSupport(AggregateOperations aggregate, List<Operation> operations) {
        testSupport.put(aggregate.simpleName(), operations);
    }

    @Override
    public void writeFrontend(ViewOperations view, List<Operation> operations) {
        views.add(view);
        exposedViews.put(view.type().simpleName(), operations);
    }

    @Override
    public Optional<String> agentContextSection(List<ExposedOperations> aggregates) {
        return Optional.of("## %s tools\n\n%s\n".formatted(id, aggregates.stream()
                .map(entry -> "- %s: %s".formatted(entry.aggregate().simpleName(),
                        entry.operations().stream().map(Operation::name).toList()))
                .reduce("", (left, right) -> left + right + "\n")));
    }

    /**
     * Returns the complete operation model of an aggregate, as derived once by the processor.
     *
     * @param aggregate the simple name of the aggregate
     * @return its operations
     */
    public AggregateOperations modelOf(String aggregate) {
        return models.get(aggregate);
    }

    /**
     * Returns the names of the operations of an aggregate that this frontend was asked to write.
     *
     * @param aggregate the simple name of the aggregate
     * @return the operation names; empty when the frontend was not called for the aggregate
     */
    public List<String> exposedNames(String aggregate) {
        return exposed.getOrDefault(aggregate, List.of()).stream().map(Operation::name).toList();
    }

    /**
     * Returns the names of the operations of an aggregate for which test support was requested.
     *
     * @param aggregate the simple name of the aggregate
     * @return the operation names
     */
    public List<String> testSupportNames(String aggregate) {
        return testSupport.getOrDefault(aggregate, List.of()).stream().map(Operation::name).toList();
    }

    /**
     * Returns the aggregates this frontend was asked to write.
     *
     * @return the simple names in the order they were written
     */
    public List<String> writtenAggregates() {
        return List.copyOf(exposed.keySet());
    }

    /**
     * Returns the views and command types this frontend was asked to write.
     *
     * @return the view operations
     */
    public List<ViewOperations> views() {
        return List.copyOf(views);
    }

    /**
     * Returns the names of the operations of a view that this frontend was asked to write.
     *
     * @param view the simple name of the view or command type
     * @return the operation names
     */
    public List<String> exposedViewNames(String view) {
        return exposedViews.getOrDefault(view, List.of()).stream().map(Operation::name).toList();
    }
}
