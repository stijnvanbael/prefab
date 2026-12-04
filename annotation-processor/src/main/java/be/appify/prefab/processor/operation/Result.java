package be.appify.prefab.processor.operation;

import be.appify.prefab.core.api.PrefabApi;
import com.palantir.javapoet.TypeName;
import java.util.List;
import java.util.Optional;

/**
 * What an operation answers with.
 *
 * @param kind     the kind of result
 * @param type     the type of the result: the aggregate, view or element type; absent for {@link ResultKind#NONE},
 *                 {@link ResultKind#ACCEPTED} and {@link ResultKind#ID}
 * @param optional whether the service answers {@code Optional.empty()} when the target does not exist
 * @param fields   the fields a frontend may send to a client: {@code ClassManifest.responseFields()} (so fields
 *                 omitted with {@code @Omit} never appear) followed by the {@code @Computed} values
 */
@PrefabApi
public record Result(ResultKind kind, Optional<TypeName> type, boolean optional, List<OperationField> fields) {

    /** Copies the fields so that the record stays immutable. */
    public Result {
        fields = List.copyOf(fields);
    }

    static Result of(ResultKind kind) {
        return new Result(kind, Optional.empty(), false, List.of());
    }
}
