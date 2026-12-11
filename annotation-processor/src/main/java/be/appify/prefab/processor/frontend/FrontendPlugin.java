package be.appify.prefab.processor.frontend;

import be.appify.prefab.core.api.Implementable;
import be.appify.prefab.core.api.PrefabApi;
import be.appify.prefab.processor.PrefabPlugin;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.operation.ViewOperations;
import java.util.List;
import java.util.Optional;
import javax.lang.model.element.TypeElement;

/**
 * A frontend: a module that generates adapters (HTTP controllers, MCP tools, GraphQL fields, screens) on top of the
 * generated application layer (decision-016).
 *
 * <p>A frontend is a {@link PrefabPlugin}, registered like any other plugin in
 * {@code META-INF/services/be.appify.prefab.processor.PrefabPlugin}. The processor derives the
 * {@linkplain AggregateOperations operations} of every aggregate once, selects the ones the frontend exposes with its
 * {@linkplain #defaultPolicy() default policy} and the {@code frontends} attributes of the application, and calls the
 * hooks below with exactly those operations. A frontend never generates or changes service methods, request records or
 * query objects and never calls another frontend's generated code.
 *
 * <p>Applications select frontends by {@linkplain #id() id}. An id that no frontend on the processor path declares is a
 * compile error, so a typo or a missing dependency never silently hides an operation.
 */
@PrefabApi
@Implementable
public interface FrontendPlugin extends PrefabPlugin {

    /**
     * The id applications use in {@code frontends = ...} and in {@code -Aprefab.frontend.<id>.default}.
     *
     * @return the id, such as {@link be.appify.prefab.core.annotations.Frontend#REST}
     */
    String id();

    /**
     * What this frontend exposes when nothing selects frontends. An application can override it with
     * {@code -Aprefab.frontend.<id>.default=all|explicit}.
     *
     * @return {@link FrontendPolicy#ALL_PUBLIC} unless overridden
     */
    default FrontendPolicy defaultPolicy() {
        return FrontendPolicy.ALL_PUBLIC;
    }

    /**
     * Generates the adapter of one aggregate. Called once per aggregate, and only when the frontend exposes at least
     * one of its operations.
     *
     * @param aggregate the aggregate with all its operations
     * @param exposed   the operations this frontend exposes; never empty
     */
    default void writeFrontend(AggregateOperations aggregate, List<Operation> exposed) {
    }

    /**
     * Generates the adapter of one view or {@code ViewCommands} type. Called once per view, and only when the frontend
     * exposes at least one of its operations.
     *
     * @param view    the view with all its operations
     * @param exposed the operations this frontend exposes; never empty
     */
    default void writeFrontend(ViewOperations view, List<Operation> exposed) {
    }

    /**
     * Generates test support for the adapter of one aggregate, such as a test client. Called right after
     * {@link #writeFrontend(AggregateOperations, List)}.
     *
     * @param aggregate the aggregate with all its operations
     * @param exposed   the operations this frontend exposes; never empty
     */
    default void writeTestSupport(AggregateOperations aggregate, List<Operation> exposed) {
    }

    /**
     * Checks original handwritten types against this frontend's generated adapters. Called by the handwritten-code
     * plugin with aggregates already filtered by that plugin's {@code @Generate} settings and operations selected for
     * this frontend. Regular and polymorphic aggregates can be included.
     *
     * @param types handwritten types from the initial processing round
     * @param aggregates aggregates with operations exposed by this frontend
     */
    default void checkHandWrittenTypes(List<TypeElement> types, List<ExposedOperations> aggregates) {
    }

    /**
     * Generates frontend-specific conformance tests. Called by the conformance plugin with aggregates already
     * filtered by {@code @Aggregate(conformanceTest = ...)} and that plugin's {@code @Generate} settings, with
     * operations selected for this frontend, and within its output-target scope. Regular and polymorphic aggregates
     * can be included.
     *
     * @param aggregates aggregates with operations exposed by this frontend
     */
    default void writeConformanceTests(List<ExposedOperations> aggregates) {
    }

    /**
     * Describes where this frontend makes operations reachable from outside, so that the security report
     * ({@code target/prefab/security-report.md}) lists each operation's method and path next to its access rule.
     * Frontends that have no method and path to report keep the default.
     *
     * @param aggregates the aggregates that have at least one operation this frontend exposes, sorted by name
     * @return one route per exposed operation that has one, in any order
     */
    default List<ExposedRoute> routes(List<ExposedOperations> aggregates) {
        return List.of();
    }

    /**
     * Contributes the section of the per-project agent context file (decision-016, "Documentation and agent
     * context") that describes what this frontend exposes: "REST endpoints", "MCP tools", "GraphQL fields" or
     * "Screens".
     *
     * @param aggregates the aggregates that have at least one operation this frontend exposes, sorted by name
     * @return the Markdown section including its heading, or empty when the frontend adds nothing
     */
    default Optional<String> agentContextSection(List<ExposedOperations> aggregates) {
        return Optional.empty();
    }
}
