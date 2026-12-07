package be.appify.prefab.core.annotations.rest;

import java.lang.annotation.Annotation;
import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Supplies REST-specific method and path overrides for one operation.
 *
 * <p>Operation annotations remain transport-neutral. When no matching override is declared, the REST frontend uses
 * the defaults for that operation kind.
 *
 * <p>Name the operation only when the annotated element does not declare exactly one. A method annotated with
 * {@code @Update} and {@code @RestEndpoint(path = "/approve")} configures its update endpoint.
 *
 * <p>The default HTTP method follows the operation: {@code POST} for create, {@code PUT} for update, {@code DELETE}
 * for delete and {@code GET} for get-by-id, list, streaming, autocomplete and download.
 */
@Target({ElementType.TYPE, ElementType.CONSTRUCTOR, ElementType.METHOD, ElementType.FIELD})
@Retention(RetentionPolicy.SOURCE)
@Repeatable(RestEndpoints.class)
public @interface RestEndpoint {
    /**
     * The operation annotation whose REST endpoint this configures.
     *
     * <p>Leave it out when the annotated element declares exactly one operation annotation: that operation is
     * configured. Set it on an aggregate type that declares several operations, or to configure an operation declared
     * on a nested element from the aggregate type. It is a compile error to omit it when the element declares none
     * or several.
     *
     * @return the operation annotation type, or {@code Annotation.class} to use the element's only operation
     */
    Class<? extends Annotation> operation() default Annotation.class;

    /**
     * Overrides the default HTTP method.
     *
     * @return the HTTP method, or an empty string to use the default of the operation
     */
    String method() default "";

    /**
     * Overrides the default path or path suffix.
     *
     * @return the path, or an empty string to use the operation default
     */
    String path() default "";
}
