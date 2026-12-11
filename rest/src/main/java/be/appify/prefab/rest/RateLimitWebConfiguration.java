package be.appify.prefab.rest;

import be.appify.prefab.core.ratelimit.RateLimiter;
import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Applies the {@link RateLimiter} of the application to the REST endpoints.
 *
 * <p>There is a limiter bean when {@code prefab.rate-limit.enabled} is {@code true} or when the application defines
 * its own; without one nothing is limited.</p>
 */
@AutoConfiguration(afterName = "be.appify.prefab.core.ratelimit.RateLimitConfiguration")
@ConditionalOnBean({PrefabCoreConfiguration.class, RateLimiter.class})
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class RateLimitWebConfiguration implements WebMvcConfigurer {
    private final RateLimiter rateLimiter;

    /**
     * Creates the configuration.
     *
     * @param rateLimiter
     *         the limiter that decides whether a client may make a request
     */
    public RateLimitWebConfiguration(RateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new RateLimitInterceptor(rateLimiter));
    }
}
