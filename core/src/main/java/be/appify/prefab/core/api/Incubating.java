package be.appify.prefab.core.api;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a type, or every type of a package, as <strong>incubating</strong>: application code may use it, but the
 * shape of the capability is still settling.
 *
 * <p>An incubating type may change in any minor release. Every such change has a changelog entry.</p>
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.PACKAGE})
public @interface Incubating {
}
