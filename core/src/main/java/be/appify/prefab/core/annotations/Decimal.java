package be.appify.prefab.core.annotations;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares the precision and scale of a {@code BigDecimal} or {@code BigInteger} field.
 *
 * <p>One declaration drives every place that stores or transports the number:
 * <ul>
 *   <li>the database column becomes {@code DECIMAL (precision, scale)}; changing the values generates a migration;</li>
 *   <li>the Avro logical type of an event field becomes {@code decimal(precision, scale)};</li>
 *   <li>a generated create or update request rejects, with {@code 400 Bad Request}, a value that has more digits than
 *   the declaration allows, instead of rounding it silently.</li>
 * </ul>
 *
 * <p>Without this annotation a {@code BigDecimal} has precision 19 and scale 4, and a {@code BigInteger} has
 * precision 38 and scale 0. On a {@code BigInteger} the scale must be 0.
 *
 * <p>When Prefab generates a Java record from an Avro schema ({@code .avsc} file), it annotates every
 * {@code BigDecimal} field with this annotation so that downstream generators (e.g., schema factories)
 * can recover the original precision and scale without re-reading the AVSC file.
 *
 * <p>Place the annotation on the aggregate field. A parameter of the {@code @Create} constructor or of an
 * {@code @Update} method with the same name and type inherits it, as it inherits the field's Jakarta Validation
 * constraints, as long as the parameter declares no constraint of its own. A parameter that declares one, such as
 * {@code @Positive}, keeps only what it declares and needs its own {@code @Decimal}.
 *
 * @see be.appify.prefab.core.annotations.AvroSchema
 */
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.CLASS)
public @interface Decimal {

    /**
     * The maximum number of significant digits, before and after the decimal point together.
     *
     * @return precision
     */
    int precision();

    /**
     * The maximum number of digits to the right of the decimal point; between 0 and the precision.
     *
     * @return scale
     */
    int scale();
}
