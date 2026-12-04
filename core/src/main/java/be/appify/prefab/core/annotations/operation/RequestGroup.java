package be.appify.prefab.core.annotations.operation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares that polymorphic operations share a generated request union.
 *
 * <p>Use the same nonblank group name on each participating create constructor or update method.
 * The declaration does not configure a frontend route.
 */
@Target({ElementType.CONSTRUCTOR, ElementType.METHOD})
@Retention(RetentionPolicy.SOURCE)
public @interface RequestGroup {
    /**
     * The shared group name within the polymorphic aggregate.
     *
     * @return the group name
     */
    String value();
}
