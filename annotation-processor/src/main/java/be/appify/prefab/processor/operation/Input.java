package be.appify.prefab.processor.operation;

import be.appify.prefab.core.api.PrefabApi;
import com.palantir.javapoet.ClassName;
import java.util.List;
import java.util.Optional;

/**
 * What a client supplies to an operation besides the keys that identify the aggregate.
 *
 * @param type   the generated request record or query type; absent when the operation takes no input
 * @param fields the fields a client may supply
 */
@PrefabApi
public record Input(Optional<ClassName> type, List<OperationField> fields) {

    /** Copies the fields so that the record stays immutable. */
    public Input {
        fields = List.copyOf(fields);
    }

    /**
     * An input without fields.
     *
     * @return the empty input
     */
    public static Input none() {
        return new Input(Optional.empty(), List.of());
    }
}
