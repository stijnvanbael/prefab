package be.appify.prefab.core.annotations;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares the readable text field used to identify an aggregate in generated screens and reference pickers.
 *
 * <p>When omitted, Prefab selects the only text field named {@code name}, {@code title} or {@code label}. If that
 * convention is ambiguous or has no match, the annotation processor reports a diagnostic.</p>
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface DisplayField {

    /**
     * The name of a text component on this aggregate.
     *
     * @return the component name
     */
    String value();
}
