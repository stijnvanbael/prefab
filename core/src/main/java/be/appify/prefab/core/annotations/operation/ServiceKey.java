package be.appify.prefab.core.annotations.operation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks an operation parameter as a separate application-service key rather than a request field.
 *
 * <p>Frontends bind the key independently of the shared service signature. REST uses a matching route
 * placeholder when present and otherwise reads it from the request body.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.SOURCE)
public @interface ServiceKey {
}
