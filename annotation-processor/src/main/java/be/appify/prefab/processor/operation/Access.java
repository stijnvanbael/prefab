package be.appify.prefab.processor.operation;

import be.appify.prefab.core.annotations.operation.Security;
import be.appify.prefab.core.api.PrefabApi;

/**
 * Frontend-neutral access rule of an operation, derived from {@link Security}. Every frontend enforces the same rule.
 *
 * @param secured   whether an authenticated caller is required
 * @param authority the required authority, or blank
 * @param role      the required role, or blank
 */
@PrefabApi
public record Access(boolean secured, String authority, String role) {

    /**
     * Derives the access rule from a {@code @Security} declaration.
     *
     * @param security the declaration on the operation annotation
     * @return the access rule
     */
    public static Access of(Security security) {
        return new Access(security.enabled(), security.authority(), security.role());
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
     * @return {@code public}, {@code authenticated}, {@code authority X} or {@code role X}
     */
    public String describe() {
        if (!secured) {
            return "public";
        }
        if (!authority.isBlank()) {
            return "authority " + authority;
        }
        return role.isBlank() ? "authenticated" : "role " + role;
    }
}
