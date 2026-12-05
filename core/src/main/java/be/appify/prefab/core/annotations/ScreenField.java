package be.appify.prefab.core.annotations;

import be.appify.prefab.core.api.Incubating;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Configures the presentation of an aggregate or view component on generated screens without changing its API contract.
 *
 * <p>Fields with an explicit order are shown first in ascending order. Fields without an order follow in record
 * component order. A hidden field is omitted from list and detail screens, but remains part of the REST contract.</p>
 *
 * <p>Incubating, like the Thymeleaf frontend whose screens it configures: it may change in a minor release.</p>
 */
@Incubating
@Target({ElementType.FIELD, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface ScreenField {

    /**
     * The position of this field relative to other explicitly ordered fields.
     *
     * @return the order, or {@link Integer#MAX_VALUE} to retain the field after explicitly ordered fields
     */
    int order() default Integer.MAX_VALUE;

    /**
     * Whether this field is left out of generated list and detail screens.
     *
     * @return {@code true} to hide this field from those screens
     */
    boolean hidden() default false;
}
