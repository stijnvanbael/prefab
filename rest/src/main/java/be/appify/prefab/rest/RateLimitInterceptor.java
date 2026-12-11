package be.appify.prefab.rest;

import be.appify.prefab.core.ratelimit.RateLimitDecision;
import be.appify.prefab.core.ratelimit.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Limits the number of requests a client makes to the REST endpoints of the application.
 *
 * <p>A client is the authenticated principal, or the remote address of an anonymous request. The interceptor runs
 * after the security filter chain, so it counts requests that reached an endpoint, with the principal that Spring
 * Security resolved. A request over the limit gets {@code 429 Too Many Requests} with a {@code Retry-After} header.
 * Actuator, OpenAPI and error endpoints are not counted.</p>
 *
 * <p>The remote address is the one the servlet container reports. Behind a proxy or load balancer, set
 * {@code server.forward-headers-strategy} so that it is the address of the client and not of the proxy.</p>
 */
class RateLimitInterceptor implements HandlerInterceptor {
    private static final Logger log = LoggerFactory.getLogger(RateLimitInterceptor.class);

    private final RateLimiter rateLimiter;

    RateLimitInterceptor(RateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        if (!isApplicationEndpoint(handler)) {
            return true;
        }
        var decision = rateLimiter.tryAcquire(clientOf(request));
        if (decision.permitted()) {
            return true;
        }
        reject(response, decision);
        return false;
    }

    private static boolean isApplicationEndpoint(Object handler) {
        return handler instanceof HandlerMethod method
                && method.getBeanType().isAnnotationPresent(RestController.class)
                && !EndpointSecurityCheck.isFrameworkType(method.getBeanType());
    }

    private static String clientOf(HttpServletRequest request) {
        var principal = request.getUserPrincipal();
        return principal != null ? "user:" + principal.getName() : "ip:" + request.getRemoteAddr();
    }

    private static void reject(HttpServletResponse response, RateLimitDecision decision) throws IOException {
        log.debug("Rate limit exceeded, retry after {} seconds", decision.retryAfterSeconds());
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(decision.retryAfterSeconds()));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(
                "{\"code\":\"TOO_MANY_REQUESTS\",\"message\":\"Too many requests, retry after %d seconds\"}"
                        .formatted(decision.retryAfterSeconds()));
    }
}
