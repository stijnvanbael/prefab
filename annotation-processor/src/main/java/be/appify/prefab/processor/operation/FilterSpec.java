package be.appify.prefab.processor.operation;

import be.appify.prefab.core.annotations.operation.Filter;
import com.palantir.javapoet.TypeName;

/**
 * A filter of a list operation.
 *
 * @param name       the query parameter (and query field) name
 * @param type       the filter value type
 * @param operator   how the value is compared to the field: contains, equals, range bound or full text
 * @param ignoreCase whether text comparison ignores case
 */
public record FilterSpec(String name, TypeName type, Filter.Operator operator, boolean ignoreCase) {
}
