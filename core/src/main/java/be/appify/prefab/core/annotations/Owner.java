package be.appify.prefab.core.annotations;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a field as the owner of a record, so that a record is only visible to, and changeable by, the principal that
 * created it.
 *
 * <p>Annotate a {@code String} or {@link be.appify.prefab.core.service.Reference Reference} field on an
 * {@link Aggregate} with {@code @Owner}. The generated service then:</p>
 * <ul>
 *   <li>sets the field from {@link be.appify.prefab.core.owner.OwnerContextProvider#currentOwnerId()} on create; the
 *       field is never part of a request record, and an anonymous principal cannot create the record;</li>
 *   <li>restricts get, list, update and delete to the records of the current owner, before filtering, paging and
 *       counting. Another principal's record is reported as not found, never as forbidden, so its existence is not
 *       revealed;</li>
 *   <li>lets principals that hold one of the {@link #bypassAuthorities()} (or one of the globally configured
 *       authorities) see and change every record. The bypass never skips tenant scoping.</li>
 * </ul>
 *
 * <p>Owner scoping fails closed: when the current owner cannot be resolved, no record is visible.</p>
 *
 * <p>Only one {@code @Owner} field is allowed per aggregate, and it must not be nullable, appear in a
 * {@link be.appify.prefab.core.annotations.operation.Create @Create} constructor or an
 * {@link be.appify.prefab.core.annotations.operation.Update @Update} method. It combines with
 * {@link TenantId @TenantId} and with {@link be.appify.prefab.core.annotations.operation.Security @Security}.</p>
 *
 * <p>Example:</p>
 * <pre>{@code
 * @Aggregate
 * @GetById
 * @GetList
 * public record Note(
 *     @Id Reference<Note> id,
 *     @Version long version,
 *     @Owner(bypassAuthorities = "ROLE_ADMIN") String createdBy,
 *     String title) {
 *
 *     @Create
 *     public Note(String title) {
 *         this(Reference.create(), 0L, null, title);
 *     }
 * }
 * }</pre>
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Owner {

    /**
     * Authorities (for example {@code "ROLE_ADMIN"}) that may see and change the records of every owner. Added to the
     * authorities configured for the whole application.
     *
     * @return the authorities that bypass owner scoping for this aggregate
     */
    String[] bypassAuthorities() default {};
}
