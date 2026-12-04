package be.appify.prefab.processor.operation;

import be.appify.prefab.core.api.PrefabApi;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.TypeName;
import java.util.List;
import java.util.Optional;

/**
 * A field of an operation's input or result.
 *
 * @param name        the field name
 * @param type        the field type
 * @param constraints the validation constraints declared on the field, such as {@code @NotNull} or {@code @FileSize}
 * @param doc         the {@code @Doc} description, if declared
 * @param example     the {@code @Example} value, if declared
 */
@PrefabApi
public record OperationField(
        String name,
        TypeName type,
        List<AnnotationSpec> constraints,
        Optional<String> doc,
        Optional<String> example
) {

    /** Copies the constraints so that the record stays immutable. */
    public OperationField {
        constraints = List.copyOf(constraints);
    }
}
