package be.appify.prefab.rest;

import be.appify.prefab.core.security.ClientIdentity;
import be.appify.prefab.core.security.RequestTarget;
import be.appify.prefab.core.security.SecurityEventType;
import be.appify.prefab.core.security.SecurityEvents;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Records a security event for every request to an application endpoint that is answered with {@code 400}, {@code 401},
 * {@code 403}, {@code 404} or {@code 429}.
 *
 * <p>It looks at the final status, after exception handling, so it sees every cause the same way: a validation error,
 * a {@code NotFoundException}, an empty {@code Optional} and a record of another owner or tenant (which deliberately
 * answers like an absent one) all end as {@code 404}. The event holds the aggregate and operation of the endpoint and
 * a pseudonym of the client. It never reads the body, the headers or the parameters of the request.</p>
 *
 * <p>It is registered before the rate limiter, so it also sees the requests that the limiter rejects.</p>
 */
class SecurityEventInterceptor implements HandlerInterceptor {
    private static final String TARGET_ATTRIBUTE = SecurityEventInterceptor.class.getName() + ".target";
    private static final Map<Integer, SecurityEventType> TYPES = Map.of(
            HttpStatus.BAD_REQUEST.value(), SecurityEventType.VALIDATION_FAILED,
            HttpStatus.UNAUTHORIZED.value(), SecurityEventType.AUTHENTICATION_FAILURE,
            HttpStatus.FORBIDDEN.value(), SecurityEventType.ACCESS_DENIED,
            HttpStatus.NOT_FOUND.value(), SecurityEventType.NOT_FOUND,
            HttpStatus.TOO_MANY_REQUESTS.value(), SecurityEventType.RATE_LIMITED);

    private final SecurityEvents events;

    SecurityEventInterceptor(SecurityEvents events) {
        this.events = events;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        ApplicationEndpoints.targetOf(handler).ifPresent(target -> request.setAttribute(TARGET_ATTRIBUTE, target));
        return true;
    }

    @Override
    public void afterCompletion(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler,
            Exception exception
    ) {
        var type = TYPES.get(response.getStatus());
        if (type != null) {
            targetOf(request).ifPresent(target -> events.rejected(type, target, ClientIdentity.of(request)));
        }
    }

    private static Optional<RequestTarget> targetOf(HttpServletRequest request) {
        return request.getAttribute(TARGET_ATTRIBUTE) instanceof RequestTarget target
                ? Optional.of(target)
                : Optional.empty();
    }
}
