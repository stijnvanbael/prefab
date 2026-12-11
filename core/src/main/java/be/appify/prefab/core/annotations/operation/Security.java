package be.appify.prefab.core.annotations.operation;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Defines security requirements for an operation. Only used as the value of the {@code security} attribute of an
 * operation annotation, such as {@code @Create(security = @Security(role = "ADMIN"))}.
 */
@Target({})
@Retention(RetentionPolicy.SOURCE)
public @interface Security {
    /**
     * Whether security is enabled for the endpoint. Default is true.
     *
     * <p>{@code enabled = false} removes the operation's own authorization rule but does not declare the endpoint
     * public: the processor warns, and the generated security conformance test fails when the endpoint is reachable
     * anonymously. Use {@link #publicAccess()} to make an endpoint public on purpose.
     *
     * @return true if security is enabled, false otherwise.
     */
    boolean enabled() default true;

    /**
     * Declares that the endpoint is public on purpose: anyone may call it without authenticating. Default is false.
     *
     * <p>The declaration is explicit and reviewable. It removes the operation's authorization rule, marks the endpoint
     * as anonymous in the security report ({@code target/prefab/security-report.md}) and tells the generated
     * security conformance test to expect anonymous access. A route is only reachable anonymously when the security
     * filter chain also permits it, for example with an {@code HttpSecurityCustomizer}. Cannot be combined with
     * {@link #role()} or {@link #authority()}.
     *
     * @return true if the endpoint is public on purpose, false otherwise.
     */
    boolean publicAccess() default false;

    /**
     * The authority required to access the endpoint. Default is no authority required.
     *
     * <p>Use this for full Spring Security authorities such as {@code ROLE_ADMIN} or
     * {@code SCOPE_messages.read}. Mutually exclusive with {@link #role()}.
     *
     * @return The authority required to access the endpoint.
     */
    String authority() default "";

    /**
     * The role required to access the endpoint. Default is no role required.
     *
     * <p>Use the unprefixed Spring Security role name such as {@code ADMIN}; generated source
     * applies role semantics via {@code hasRole("ADMIN")}. Mutually exclusive with
     * {@link #authority()}.
     *
     * @return The required role name.
     */
    String role() default "";
}
