package be.appify.prefab.core.api;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a type, or every type of a package, as <strong>internal</strong>: it is implementation of Prefab itself.
 *
 * <p>There is no compatibility promise. Application code and generated code must not use it. A type without any
 * tier marker is internal as well; this marker makes that choice explicit and reviewable. Types in a package named
 * {@code internal} need no marker.</p>
 *
 * <p>On a method, constructor or field the marker carves an exception out of an {@linkplain PrefabApi API} type: the
 * member is public only because Prefab's own modules call it, and the compatibility promise of the type does not
 * cover it.</p>
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.PACKAGE, ElementType.METHOD, ElementType.CONSTRUCTOR, ElementType.FIELD})
public @interface PrefabInternal {
}
