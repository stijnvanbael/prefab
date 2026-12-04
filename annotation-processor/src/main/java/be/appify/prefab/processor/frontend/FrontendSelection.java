package be.appify.prefab.processor.frontend;

import be.appify.prefab.core.annotations.Exposure;
import be.appify.prefab.core.api.PrefabApi;
import be.appify.prefab.processor.operation.Operation;
import java.util.Set;

/**
 * Decides whether a frontend exposes an operation (decision-016, "Exposure selection").
 *
 * <ol>
 *   <li>An operation that resolves to {@link Exposure#INTERNAL} is exposed by no frontend.</li>
 *   <li>The frontends declared on the operation replace those declared on the aggregate.</li>
 *   <li>When nothing is declared, the frontend's default policy applies.</li>
 * </ol>
 *
 * @param frontend the id of the frontend that asks, such as {@code "rest"}
 * @param policy   what the frontend exposes when nothing is declared
 */
@PrefabApi
public record FrontendSelection(String frontend, FrontendPolicy policy) {

    /**
     * Returns whether this frontend exposes the operation.
     *
     * @param operation          the operation
     * @param aggregateFrontends the frontends declared on the aggregate (or view); empty when none
     * @return {@code true} when the frontend must expose the operation
     */
    public boolean exposes(Operation operation, Set<String> aggregateFrontends) {
        var operationExposed = isExposed(operation.exposure(), operation.frontends(), aggregateFrontends);
        if (!operationExposed) {
            return false;
        }
        return !(operation instanceof Operation.Create create)
                || create.pairedUpdate()
                        .map(update -> isExposed(update.exposure(), update.frontends(), aggregateFrontends))
                        .orElse(true);
    }

    /**
     * Same decision for the parts an operation annotation does not model, such as a whole aggregate whose
     * {@link Exposure} is already resolved by the caller.
     *
     * @param operationFrontends the frontends declared on the operation; empty when none
     * @param aggregateFrontends the frontends declared on the aggregate; empty when none
     * @return {@code true} when the frontend is selected, or nothing is selected and the policy is
     *         {@link FrontendPolicy#ALL_PUBLIC}
     */
    public boolean selects(Set<String> operationFrontends, Set<String> aggregateFrontends) {
        var declared = operationFrontends.isEmpty() ? aggregateFrontends : operationFrontends;
        return declared.isEmpty() ? policy == FrontendPolicy.ALL_PUBLIC : declared.contains(frontend);
    }

    private boolean isExposed(
            Exposure exposure,
            Set<String> operationFrontends,
            Set<String> aggregateFrontends
    ) {
        return exposure == Exposure.PUBLIC && selects(operationFrontends, aggregateFrontends);
    }
}
