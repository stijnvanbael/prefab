package be.appify.prefab.spike.frontend;

import be.appify.prefab.core.annotations.operation.Security;

/**
 * Frontend-neutral access rule of an operation, derived from {@code @Security}. Every frontend, and in the target
 * design the shared service, enforces the same rule.
 *
 * @param secured   whether an authenticated caller is required
 * @param authority the required authority, or blank
 * @param role      the required role, or blank
 */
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
     * Renders the rule as a Spring Security method-security expression, as REST does today.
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
}
