package be.appify.prefab.core.ratelimit;

import be.appify.prefab.core.api.PrefabApi;
import java.time.Duration;

/**
 * The answer of a {@link RateLimiter}.
 *
 * @param permitted
 *         whether the request may proceed
 * @param retryAfter
 *         when a rejected client may try again; {@link Duration#ZERO} for a permitted request
 */
@PrefabApi
public record RateLimitDecision(boolean permitted, Duration retryAfter) {

    /** Makes sure a decision always has a retry delay. */
    public RateLimitDecision {
        if (retryAfter == null || retryAfter.isNegative()) {
            throw new IllegalArgumentException("retryAfter must not be null or negative");
        }
    }

    /**
     * A decision that lets the request proceed.
     *
     * @return the decision
     */
    public static RateLimitDecision allowed() {
        return new RateLimitDecision(true, Duration.ZERO);
    }

    /**
     * A decision that rejects the request.
     *
     * @param retryAfter
     *         when the client may try again
     * @return the decision
     */
    public static RateLimitDecision rejected(Duration retryAfter) {
        return new RateLimitDecision(false, retryAfter);
    }

    /**
     * The value of the {@code Retry-After} header: whole seconds, rounded up, at least 1.
     *
     * @return the number of seconds to wait
     */
    public long retryAfterSeconds() {
        var seconds = (retryAfter.toMillis() + 999) / 1000;
        return Math.max(1, seconds);
    }
}
