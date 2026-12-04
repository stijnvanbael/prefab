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
 */
@Target({ElementType.TYPE, ElementType.CONSTRUCTOR, ElementType.METHOD, ElementType.FIELD})
@Retention(RetentionPolicy.SOURCE)
@Repeatable(RestEndpoints.class)
public @interface RestEndpoint {
    /**
     * The operation annotation whose REST endpoint this configures.
     *
     * @return the operation annotation type
     */
    Class<? extends Annotation> operation();

    /**
     * Overrides the default HTTP method.
     *
     * @return the HTTP method, or an empty string to use the operation default
     */
    String method() default "";

    /**
     * Overrides the default path or path suffix.
     *
     * @return the path, or an empty string to use the operation default
     */
    String path() default "";
}
