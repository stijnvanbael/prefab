package be.appify.prefab.core.annotations.operation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Pairs a create constructor with an update operation to form a shared create-or-update service operation.
 */
@Target(ElementType.CONSTRUCTOR)
@Retention(RetentionPolicy.SOURCE)
public @interface CreateOrUpdate {
    /**
     * The name of the {@link Update}-annotated method to call when the aggregate exists.
     *
     * @return the update method name
     */
    String update();

    /**
     * The create constructor parameter used to look up an existing aggregate.
     *
     * @return the lookup parameter name
     */
    String lookupKey();
}
