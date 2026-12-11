package be.appify.prefab.core.ratelimit;

import java.time.Duration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/**
 * Registers the in-memory {@link RateLimiter} when {@code prefab.rate-limit.enabled} is {@code true}.
 *
 * <p>Rate limiting is opt-in in 1.x, because a default that rejects legitimate traffic breaks a running application
 * (decision-030). The limit is {@code prefab.rate-limit.capacity} requests (default 100) per
 * {@code prefab.rate-limit.refill-period} (default one minute). A {@link RateLimiter} bean of the application
 * replaces this one.</p>
 */
@AutoConfiguration
@ConditionalOnProperty(name = "prefab.rate-limit.enabled", havingValue = "true")
public class RateLimitConfiguration {
    private static final int DEFAULT_CAPACITY = 100;
    private static final Duration DEFAULT_REFILL_PERIOD = Duration.ofMinutes(1);

    /** Constructs a new RateLimitConfiguration. */
    public RateLimitConfiguration() {
    }

    /**
     * Registers the in-memory limiter.
     *
     * @param environment
     *         the environment with the {@code prefab.rate-limit.*} properties
     * @return the limiter
     */
    @Bean
    @ConditionalOnMissingBean
    public RateLimiter rateLimiter(Environment environment) {
        var binder = Binder.get(environment);
        var capacity = binder.bind("prefab.rate-limit.capacity", Integer.class).orElse(DEFAULT_CAPACITY);
        var refillPeriod = binder.bind("prefab.rate-limit.refill-period", Duration.class)
                .orElse(DEFAULT_REFILL_PERIOD);
        return new InMemoryRateLimiter(capacity, refillPeriod);
    }
}
