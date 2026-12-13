package be.appify.prefab.security;

import be.appify.prefab.core.security.ClientIdentity;
import be.appify.prefab.core.security.RequestTargetResolver;
import be.appify.prefab.core.security.SecurityEventType;
import be.appify.prefab.core.security.SecurityEvents;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

/**
 * Records the requests that the security filter chain rejects, before Spring MVC dispatches them, as security events.
 *
 * <p>Both handlers answer exactly as Spring Security's bearer token handlers do; the only addition is the event. The
 * event holds the aggregate and operation the request was aimed at, when the matching controller method is found, and
 * a pseudonym of the client. Neither the token nor any other header is read.</p>
 */
final class SecurityEventRecording {
    private SecurityEventRecording() {
    }

    /**
     * The entry point that answers {@code 401} with a {@code WWW-Authenticate} challenge and records the failure.
     *
     * @param events
     *         the recorder
     * @param resolver
     *         finds the endpoint of the request
     * @return the entry point
     */
    static AuthenticationEntryPoint authenticationEntryPoint(SecurityEvents events, RequestTargetResolver resolver) {
        var delegate = new BearerTokenAuthenticationEntryPoint();
        return (request, response, exception) -> {
            events.rejected(SecurityEventType.AUTHENTICATION_FAILURE, resolver.resolve(request),
                    ClientIdentity.of(request));
            delegate.commence(request, response, exception);
        };
    }

    /**
     * The handler that answers {@code 403} and records the denial.
     *
     * @param events
     *         the recorder
     * @param resolver
     *         finds the endpoint of the request
     * @return the handler
     */
    static AccessDeniedHandler accessDeniedHandler(SecurityEvents events, RequestTargetResolver resolver) {
        var delegate = new BearerTokenAccessDeniedHandler();
        return (request, response, exception) -> {
            events.rejected(SecurityEventType.ACCESS_DENIED, resolver.resolve(request), ClientIdentity.of(request));
            delegate.handle(request, response, exception);
        };
    }
}
