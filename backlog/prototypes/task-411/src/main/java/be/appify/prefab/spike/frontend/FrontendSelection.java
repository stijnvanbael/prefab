package be.appify.prefab.spike.frontend;

import be.appify.prefab.core.annotations.Exposure;
import java.util.Set;

/**
 * Decides whether a frontend exposes an operation (decision-015, "Exposure selection").
 *
 * <ol>
 *   <li>{@link Exposure#INTERNAL} exposes the operation on no frontend.</li>
 *   <li>Frontends declared on the operation replace those declared on the aggregate.</li>
 *   <li>Without a declaration, the frontend's default policy applies.</li>
 * </ol>
 *
 * @param frontend      the id of the frontend asking, such as {@code "rest"}
 * @param defaultPolicy what the frontend exposes when nothing is declared
 */
public record FrontendSelection(String frontend, DefaultPolicy defaultPolicy) {

    /** What a frontend exposes when neither the operation nor the aggregate selects frontends. */
    public enum DefaultPolicy {
        /** Every public operation: REST, GraphQL and the Thymeleaf admin UI. */
        ALL_PUBLIC,
        /** Only operations that select the frontend: MCP, where each tool is a deliberate choice. */
        EXPLICIT
    }

    /**
     * Returns whether this frontend exposes the operation.
     *
     * @param operation          the operation's traits
     * @param aggregateFrontends the frontends declared on the aggregate; empty when none
     * @return {@code true} when the frontend must generate the operation
     */
    public boolean exposes(OperationTraits operation, Set<String> aggregateFrontends) {
        if (operation.exposure() != Exposure.PUBLIC) {
            return false;
        }
        var declared = operation.frontends().isEmpty() ? aggregateFrontends : operation.frontends();
        if (declared.isEmpty()) {
            return defaultPolicy == DefaultPolicy.ALL_PUBLIC;
        }
        return declared.contains(frontend);
    }
}
