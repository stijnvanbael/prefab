package be.appify.prefab.processor.operation;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.api.PrefabApi;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import com.palantir.javapoet.ClassName;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import javax.lang.model.element.Element;

/**
 * The operations of one aggregate, derived once from its annotations and the names of the generated application layer.
 *
 * <p>Every frontend receives the same instance (decision-016), so that the REST controllers, an MCP tool list, a
 * GraphQL schema and the agent context describe the same surface. The model is immutable and contains no protocol
 * bindings.
 *
 * @param aggregate   the aggregate type
 * @param plural      the plural name of the aggregate
 * @param frontends   the frontends declared on the aggregate; empty when it declares none
 * @param parent      the parent of a child aggregate
 * @param tenantField the name of the {@code @TenantId} field, which the service scopes every operation by
 * @param subtypes    the subtypes of a polymorphic aggregate; empty for a plain aggregate
 * @param operations  the operations in a stable order: create, get by id, list, updates, delete, downloads, streams,
 *                    autocompletes
 * @param shape       the frontend-neutral structural description of the aggregate
 * @param source      the aggregate type element
 */
@PrefabApi
public record AggregateOperations(
        ClassName aggregate,
        String plural,
        Set<String> frontends,
        Optional<ParentRef> parent,
        Optional<String> tenantField,
        List<ClassName> subtypes,
        List<Operation> operations,
        AggregateShape shape,
        Element source
) {

    /** Copies the collections so that the record stays immutable. */
    public AggregateOperations {
        frontends = Set.copyOf(frontends);
        subtypes = List.copyOf(subtypes);
        operations = List.copyOf(operations);
    }

    /**
     * Derives the operations of an aggregate.
     *
     * @param manifest the aggregate
     * @return its operations; the list is empty when the aggregate declares none
     */
    public static AggregateOperations of(AggregateManifest manifest) {
        return new OperationFactory(manifest).operations();
    }

    /**
     * Derives the operations of a polymorphic aggregate: creates and updates per subtype, and the operations declared
     * on the sealed interface.
     *
     * @param manifest the polymorphic aggregate
     * @return its operations
     */
    public static AggregateOperations of(PolymorphicAggregateManifest manifest) {
        return new OperationFactory(manifest).operations();
    }

    /**
     * Returns the simple name of the aggregate.
     *
     * @return the simple name, such as {@code Todo}
     */
    public String simpleName() {
        return aggregate.simpleName();
    }

    /**
     * Returns the package of the aggregate.
     *
     * @return the package name
     */
    public String packageName() {
        return aggregate.packageName();
    }

    /**
     * Returns whether the aggregate is a sealed interface with subtypes.
     *
     * @return {@code true} for a polymorphic aggregate
     */
    public boolean isPolymorphic() {
        return !subtypes.isEmpty();
    }

    /**
     * Returns the operations that satisfy a predicate, in model order.
     *
     * @param filter the condition, typically a {@link be.appify.prefab.processor.frontend.FrontendSelection}
     * @return the matching operations
     */
    public List<Operation> operations(Predicate<Operation> filter) {
        return operations.stream().filter(filter).toList();
    }

    /**
     * Returns the operations of the given kind.
     *
     * @param kind the operation type, such as {@code Operation.Update.class}
     * @param <T>  the operation type
     * @return the matching operations in model order
     */
    public <T extends Operation> List<T> operationsOf(Class<T> kind) {
        return operations.stream().filter(kind::isInstance).map(kind::cast).toList();
    }

    static Set<String> declaredOn(Element element) {
        var aggregate = element.getAnnotation(Aggregate.class);
        return aggregate == null ? Set.of() : Set.of(aggregate.frontends());
    }
}
