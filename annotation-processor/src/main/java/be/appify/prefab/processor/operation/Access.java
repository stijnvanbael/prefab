package be.appify.prefab.processor.operation;

import be.appify.prefab.core.annotations.operation.Security;
import be.appify.prefab.core.api.PrefabApi;

/**
 * Frontend-neutral access rule of an operation, derived from {@link Security}. Every frontend enforces the same rule.
 *
 * @param secured        whether an authenticated caller is required
 * @param authority      the required authority, or blank
 * @param role           the required role, or blank
 * @param declaredPublic whether the operation explicitly declares itself public with
 *                       {@code @Security(publicAccess = true)}; always {@code false} for a secured operation
 */
@PrefabApi
public record Access(boolean secured, String authority, String role, boolean declaredPublic) {

    /**
     * Creates the access rule of an operation that is not declared public. Equivalent to
     * {@code new Access(secured, authority, role, false)}.
     *
     * @param secured   whether an authenticated caller is required
     * @param authority the required authority, or blank
     * @param role      the required role, or blank
     */
    public Access(boolean secured, String authority, String role) {
        this(secured, authority, role, false);
    }

    /**
     * Derives the access rule from a {@code @Security} declaration.
     *
     * @param security the declaration on the operation annotation
     * @return the access rule
     */
    public static Access of(Security security) {
        return security.publicAccess()
                ? new Access(false, security.authority(), security.role(), true)
                : new Access(security.enabled(), security.authority(), security.role());
    }

    /**
     * Whether the operation can be called without authenticating.
     *
     * @return {@code true} when no authentication is required, whether declared public or not
     */
    public boolean anonymous() {
        return !secured;
    }

    /**
     * Renders the rule as a Spring Security method-security expression, exactly as the REST controllers do.
     *
     * @return the {@code @PreAuthorize} expression
     */
    public String expression() {
        if (!secured) {
            return "permitAll()";
        }
        if (!authority.isBlank()) {
            return "hasAuthority('%s')".formatted(authority);
        }
        return role.isBlank() ? "isAuthenticated()" : "hasRole('%s')".formatted(role);
    }

    /**
     * Describes the rule for documentation and agent context.
     *
     * @return {@code public}, {@code anonymous, not declared public}, {@code authenticated}, {@code authority X} or
     *         {@code role X}
     */
    public String describe() {
        if (declaredPublic) {
            return "public";
        }
        if (!secured) {
            return "anonymous, not declared public";
        }
        if (!authority.isBlank()) {
            return "authority " + authority;
        }
        return role.isBlank() ? "authenticated" : "role " + role;
    }
}
