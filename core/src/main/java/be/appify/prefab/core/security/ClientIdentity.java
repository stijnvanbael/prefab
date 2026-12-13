package be.appify.prefab.core.security;

import be.appify.prefab.core.api.PrefabApi;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Names the client of a request the way the rate limiter and the security events do.
 */
@PrefabApi
public final class ClientIdentity {

    private ClientIdentity() {
    }

    /**
     * The client of a request: {@code user:<name>} for an authenticated principal, {@code ip:<address>} otherwise.
     *
     * @param request
     *         the request
     * @return the client key
     */
    public static String of(HttpServletRequest request) {
        var principal = request.getUserPrincipal();
        return principal != null ? "user:" + principal.getName() : "ip:" + request.getRemoteAddr();
    }
}
