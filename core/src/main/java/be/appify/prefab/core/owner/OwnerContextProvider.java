package be.appify.prefab.core.owner;

import be.appify.prefab.core.api.Implementable;
import be.appify.prefab.core.api.PrefabApi;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;

/**
 * Resolves the owner (the authenticated principal) of the ongoing request, for aggregates with an
 * {@link be.appify.prefab.core.annotations.Owner @Owner} field.
 *
 * <p>With {@code prefab-security} on the classpath a default implementation based on the Spring Security
 * authentication is registered; provide your own bean to take the owner from another source. Without any
 * implementation no owner can be resolved, so owner-scoped records are invisible.</p>
 *
 * <p>Example, owner taken from a JWT claim:</p>
 * <pre>{@code
 * @Component
 * class JwtOwnerContextProvider implements OwnerContextProvider {
 *     @Override
 *     public Optional<String> currentOwnerId() {
 *         return Optional.ofNullable(SecurityContextHolder.getContext().getAuthentication())
 *                 .filter(JwtAuthenticationToken.class::isInstance)
 *                 .map(auth -> ((JwtAuthenticationToken) auth).getToken().getSubject());
 *     }
 * }
 * }</pre>
 */
@PrefabApi
@Implementable
public interface OwnerContextProvider {

    /**
     * Returns the identifier of the current owner, or empty when the principal is anonymous or unknown. An empty
     * result hides every owned record; it never disables scoping.
     *
     * @return the owner identifier of the current request
     */
    Optional<String> currentOwnerId();

    /**
     * Returns the authorities of the current principal, which are compared with the bypass authorities.
     *
     * @return the authorities of the current principal; empty by default
     */
    default Set<String> currentAuthorities() {
        return Set.of();
    }

    /**
     * Returns the authorities that bypass owner scoping for every aggregate.
     *
     * @return the application-wide bypass authorities; empty by default
     */
    default Set<String> bypassAuthorities() {
        return Set.of();
    }

    /**
     * Returns the owner of a record that is about to be created.
     *
     * @return the identifier of the current owner
     * @throws OwnerRequiredException when no owner can be resolved
     */
    default String requireOwnerId() {
        return currentOwnerId()
                .filter(id -> !id.isBlank())
                .orElseThrow(OwnerRequiredException::new);
    }

    /**
     * Resolves the records the current principal may reach.
     *
     * @param aggregateBypassAuthorities the authorities that bypass scoping for the aggregate at hand
     * @return {@link OwnerScope#all()} for a bypassing principal, the scope of the current owner, or
     *         {@link OwnerScope#none()} when no owner can be resolved
     */
    default OwnerScope scope(Collection<String> aggregateBypassAuthorities) {
        var authorities = currentAuthorities();
        var bypasses = authorities.stream()
                .anyMatch(authority -> bypassAuthorities().contains(authority)
                        || aggregateBypassAuthorities.contains(authority));
        if (bypasses) {
            return OwnerScope.all();
        }
        return currentOwnerId()
                .filter(id -> !id.isBlank())
                .map(OwnerScope::only)
                .orElseGet(OwnerScope::none);
    }
}
