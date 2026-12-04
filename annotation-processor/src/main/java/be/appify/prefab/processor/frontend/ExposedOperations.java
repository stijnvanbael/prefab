package be.appify.prefab.processor.frontend;

import be.appify.prefab.core.api.PrefabApi;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import java.util.List;

/**
 * The operations of one aggregate that a frontend exposes.
 *
 * @param aggregate  the aggregate with all its operations
 * @param operations the operations the frontend exposes, in model order
 */
@PrefabApi
public record ExposedOperations(AggregateOperations aggregate, List<Operation> operations) {

    /** Copies the operations so that the record stays immutable. */
    public ExposedOperations {
        operations = List.copyOf(operations);
    }
}
