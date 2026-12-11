package be.appify.prefab.core.ratelimit;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.LongSupplier;

/**
 * A token bucket per client, kept in the memory of one application instance.
 *
 * <p>Every client has a bucket that holds up to {@code capacity} tokens and gets {@code capacity} tokens back per
 * {@code refillPeriod}. A request takes one token, so a client can burst up to the capacity and then sustain
 * {@code capacity} requests per period. A bucket that has been idle for a whole period is full again, which is what a
 * new bucket looks like, so such buckets are dropped and the memory use follows the number of clients active within
 * one period.</p>
 *
 * <p>Instances do not share their counts: with N instances a client may make up to N times the capacity. Register
 * another {@link RateLimiter} to share them.</p>
 */
public final class InMemoryRateLimiter implements RateLimiter {
    private static final long PURGE_EVERY = 1024;

    private final int capacity;
    private final long refillPeriodNanos;
    private final LongSupplier nanoClock;
    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final AtomicLong requests = new AtomicLong();

    /**
     * Creates a limiter.
     *
     * @param capacity
     *         the burst size, and the number of requests per refill period; at least 1
     * @param refillPeriod
     *         the time in which an empty bucket fills up again; positive
     * @throws IllegalArgumentException
     *         when the capacity or the period is not positive
     */
    public InMemoryRateLimiter(int capacity, Duration refillPeriod) {
        this(capacity, refillPeriod, System::nanoTime);
    }

    InMemoryRateLimiter(int capacity, Duration refillPeriod, LongSupplier nanoClock) {
        if (capacity < 1) {
            throw new IllegalArgumentException(
                    "prefab.rate-limit.capacity must be at least 1 but was %d".formatted(capacity));
        }
        if (refillPeriod == null || refillPeriod.isZero() || refillPeriod.isNegative()) {
            throw new IllegalArgumentException(
                    "prefab.rate-limit.refill-period must be positive but was %s".formatted(refillPeriod));
        }
        this.capacity = capacity;
        this.refillPeriodNanos = refillPeriod.toNanos();
        this.nanoClock = nanoClock;
    }

    @Override
    public RateLimitDecision tryAcquire(String key) {
        var now = nanoClock.getAsLong();
        if (requests.incrementAndGet() % PURGE_EVERY == 0) {
            purgeIdleBuckets(now);
        }
        return buckets.computeIfAbsent(key, ignored -> new Bucket(capacity, now)).take(now);
    }

    int trackedClients() {
        return buckets.size();
    }

    // A bucket that is full is the same as a bucket that does not exist, so dropping it loses nothing. A request that
    // took a bucket just before it was dropped consumes a token that is forgotten: one extra request at worst.
    private void purgeIdleBuckets(long now) {
        buckets.keySet().forEach(key -> buckets.computeIfPresent(key,
                (ignored, bucket) -> bucket.isFullAt(now) ? null : bucket));
    }

    private final class Bucket {
        private final ReentrantLock lock = new ReentrantLock();
        private double tokens;
        private long updatedAt;

        Bucket(double tokens, long now) {
            this.tokens = tokens;
            this.updatedAt = now;
        }

        RateLimitDecision take(long now) {
            lock.lock();
            try {
                refill(now);
                if (tokens >= 1) {
                    tokens -= 1;
                    return RateLimitDecision.allowed();
                }
                var missing = 1 - tokens;
                var nanosToWait = (long) Math.ceil(missing * refillPeriodNanos / capacity);
                return RateLimitDecision.rejected(Duration.ofNanos(nanosToWait));
            } finally {
                lock.unlock();
            }
        }

        boolean isFullAt(long now) {
            lock.lock();
            try {
                refill(now);
                return tokens >= capacity;
            } finally {
                lock.unlock();
            }
        }

        private void refill(long now) {
            var elapsed = Math.max(0, now - updatedAt);
            tokens = Math.min(capacity, tokens + (double) elapsed * capacity / refillPeriodNanos);
            updatedAt = now;
        }
    }
}
