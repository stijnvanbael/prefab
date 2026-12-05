package be.appify.prefab.core.annotations.operation;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Describes a single sort criterion, used by {@link GetList#sorted()}.
 */
@Target({})
@Retention(RetentionPolicy.SOURCE)
public @interface SortOrder {
    /**
     * The name of the property to sort on. Must be a property of the aggregate root.
     *
     * @return The property name.
     */
    String property();

    /**
     * The sort direction. Default is ascending.
     *
     * @return The sort direction.
     */
    Direction direction() default Direction.ASCENDING;

    /**
     * Sort direction.
     */
    enum Direction {
        /** Ascending order. */
        ASCENDING,
        /** Descending order. */
        DESCENDING
    }
}
