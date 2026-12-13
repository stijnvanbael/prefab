package be.appify.prefab.core.security;

import be.appify.prefab.core.api.Implementable;
import be.appify.prefab.core.api.PrefabApi;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Finds the aggregate and operation a request is aimed at, for requests that are rejected before an endpoint runs
 * (for example by the security filter chain).
 *
 * <p>{@code prefab-rest} provides one that asks Spring MVC which controller method matches the request.</p>
 */
@PrefabApi
@Implementable
public interface RequestTargetResolver {

    /**
     * Resolves the target of a request without handling it.
     *
     * @param request
     *         the request
     * @return the target, or {@link RequestTarget#unknown()} when no endpoint of the application matches
     */
    RequestTarget resolve(HttpServletRequest request);
}
