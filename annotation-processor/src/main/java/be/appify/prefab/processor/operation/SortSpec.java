package be.appify.prefab.processor.operation;

/**
 * A default sort criterion of a list operation, applied by the service when a client does not sort.
 *
 * @param property   the property to sort on
 * @param descending whether the order is descending
 */
public record SortSpec(String property, boolean descending) {
}
