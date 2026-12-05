package be.appify.prefab.core.api;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks an {@linkplain PrefabApi API} interface or abstract class as <strong>call-only</strong>: Prefab implements it
 * and applications only call it, for example a {@code Store} or a {@code PrefabStream}.
 *
 * <p>An application must not implement or extend the type, not even in a test double or a decorator. A minor release
 * may therefore add abstract methods to it, which breaks such an implementation. Contrast with
 * {@link Implementable}.</p>
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface CallOnly {
}
