package be.appify.prefab.processor.operation;

import be.appify.prefab.core.api.PrefabApi;
import com.palantir.javapoet.ClassName;
import java.util.List;
import java.util.Optional;

/**
 * Frontend-neutral structural description of an aggregate and its response shape.
 *
 * @param type           the aggregate type
 * @param fields         all declared instance fields
 * @param responseFields fields exposed in the aggregate response, including computed fields on a regular aggregate
 * @param idField        the identifier field name, if declared
 * @param asyncCommit    whether operations commit asynchronously
 * @param doc            the aggregate documentation, if declared
 * @param subtypes       the concrete variants of a polymorphic aggregate
 */
@PrefabApi
public record AggregateShape(
        ClassName type,
        List<OperationField> fields,
        List<OperationField> responseFields,
        Optional<String> idField,
        boolean asyncCommit,
        Optional<String> doc,
        List<AggregateShape> subtypes
) {

    /** Copies collections so the shape stays immutable. */
    public AggregateShape {
        fields = List.copyOf(fields);
        responseFields = List.copyOf(responseFields);
        subtypes = List.copyOf(subtypes);
    }
}
