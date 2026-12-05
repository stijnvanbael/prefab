package be.appify.prefab.core.api;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks an {@linkplain PrefabApi API} interface or abstract class as <strong>implementable</strong>: applications (or
 * plugins) are meant to implement or extend it, for example a {@code TenantContextProvider}, a {@code Migration} or a
 * processor plugin.
 *
 * <p>Because an application may implement the type, a minor release never adds an abstract method to it. New
 * members arrive as {@code default} methods. Contrast with {@link CallOnly}.</p>
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Implementable {
}
