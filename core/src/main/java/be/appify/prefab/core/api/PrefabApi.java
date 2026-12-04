package be.appify.prefab.core.api;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a type, or every type of a package, as <strong>API</strong>: application code may depend on it.
 *
 * <p>API types follow semantic versioning. A breaking change happens only in a major release, after a deprecation
 * cycle, and is listed in the changelog with its upgrade recipe. See decision-020 and the extension point guide.</p>
 *
 * <p>The tier of a type is resolved from the type itself, then its enclosing types, then its package. A type
 * without a marker is {@linkplain PrefabInternal internal}. A member of an API type that is marked
 * {@code @PrefabInternal} is the exception: it is not covered by the promise.</p>
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.PACKAGE})
public @interface PrefabApi {
}
