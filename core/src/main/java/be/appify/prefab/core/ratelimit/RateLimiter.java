package be.appify.prefab.core.ratelimit;

import be.appify.prefab.core.api.Implementable;
import be.appify.prefab.core.api.PrefabApi;

/**
 * Decides whether a client may make another request.
 *
 * <p>With {@code prefab.rate-limit.enabled=true} an {@link InMemoryRateLimiter} is registered, which counts per
 * application instance. Provide your own bean to share the count between instances, for example one backed by
 * Redis or Bucket4j; the generated endpoints then use it instead.</p>
 *
 * <p>Example, a limiter that delegates to a shared store:</p>
 * <pre>{@code
 * @Component
 * class SharedRateLimiter implements RateLimiter {
 *     @Override
 *     public RateLimitDecision tryAcquire(String key) {
 *         var probe = bucketFor(key).tryConsumeAndReturnRemaining(1);
 *         return probe.isConsumed()
 *                 ? RateLimitDecision.allowed()
 *                 : RateLimitDecision.rejected(Duration.ofNanos(probe.getNanosToWaitForRefill()));
 *     }
 * }
 * }</pre>
 */
@PrefabApi
@Implementable
public interface RateLimiter {

    /**
     * Counts one request of a client and says whether it is allowed.
     *
     * @param key
     *         identifies the client: {@code user:<name>} for an authenticated principal, {@code ip:<address>} for an
     *         anonymous request
     * @return the decision; a rejection says when the client may try again
     */
    RateLimitDecision tryAcquire(String key);
}
