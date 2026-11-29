package be.appify.prefab.spike.frontend;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Prototype stand-in for the proposed {@code frontends} attribute of {@code @Aggregate} and the operation
 * annotations (decision-015). Lists the ids of the frontends that expose an aggregate or one of its operations.
 */
@Target({ElementType.TYPE, ElementType.CONSTRUCTOR, ElementType.METHOD})
@Retention(RetentionPolicy.SOURCE)
public @interface Frontends {
    /**
     * The frontend ids, such as {@code "rest"} or {@code "mcp"}.
     *
     * @return the frontends that expose the annotated element
     */
    String[] value();
}
