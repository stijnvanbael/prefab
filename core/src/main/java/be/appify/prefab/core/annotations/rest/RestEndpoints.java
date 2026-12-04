package be.appify.prefab.core.annotations.rest;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Container for multiple {@link RestEndpoint} overrides on the same element. */
@Target({ElementType.TYPE, ElementType.CONSTRUCTOR, ElementType.METHOD, ElementType.FIELD})
@Retention(RetentionPolicy.SOURCE)
public @interface RestEndpoints {
    /**
     * The REST endpoint overrides.
     *
     * @return the configured overrides
     */
    RestEndpoint[] value();
}
