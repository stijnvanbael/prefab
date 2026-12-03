package be.appify.prefab.core.annotations.operation;

import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.core.annotations.Aggregate;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Binds a frontend view record to the aggregate whose generated service supplies its source rows.
 *
 * @see Aggregate
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.SOURCE)
public @interface ViewOf {
    /**
     * The aggregate that supplies this view's source data.
     *
     * @return the aggregate type
     */
    Class<?> value();

    /**
     * The ids of the frontends that expose this operation, such as {@link Frontend#REST} or {@link Frontend#MCP}.
     * Replaces the frontends declared on the aggregate for this operation. When empty, the aggregate's selection
     * applies, and without one every frontend uses its default policy: REST exposes every public operation, MCP only
     * what selects it. An {@code Exposure.INTERNAL} operation is exposed by no frontend.
     *
     * @return the frontend ids, or an empty array to inherit
     */
    String[] frontends() default {};
}
