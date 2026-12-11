package be.appify.prefab.core.ratelimit;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InMemoryRateLimiterTest {
    private final AtomicLong clock = new AtomicLong();
    private final InMemoryRateLimiter limiter = new InMemoryRateLimiter(3, Duration.ofSeconds(30), clock::get);

    @Test
    void allowsABurstUpToTheCapacityAndThenRejects() {
        assertThat(limiter.tryAcquire("user:ann").permitted()).isTrue();
        assertThat(limiter.tryAcquire("user:ann").permitted()).isTrue();
        assertThat(limiter.tryAcquire("user:ann").permitted()).isTrue();

        var rejected = limiter.tryAcquire("user:ann");

        assertThat(rejected.permitted()).isFalse();
        assertThat(rejected.retryAfter()).isEqualTo(Duration.ofSeconds(10));
        assertThat(rejected.retryAfterSeconds()).isEqualTo(10);
    }

    @Test
    void countsEveryClientSeparately() {
        exhaust("user:ann");

        assertThat(limiter.tryAcquire("user:ann").permitted()).isFalse();
        assertThat(limiter.tryAcquire("user:bob").permitted()).isTrue();
        assertThat(limiter.tryAcquire("ip:10.0.0.1").permitted()).isTrue();
    }

    @Test
    void refillsTokensGraduallyOverThePeriod() {
        exhaust("user:ann");

        advance(Duration.ofSeconds(9));
        assertThat(limiter.tryAcquire("user:ann").permitted()).isFalse();

        advance(Duration.ofSeconds(1));
        assertThat(limiter.tryAcquire("user:ann").permitted()).isTrue();
        assertThat(limiter.tryAcquire("user:ann").permitted()).isFalse();
    }

    @Test
    void neverHoldsMoreThanTheCapacity() {
        limiter.tryAcquire("user:ann");

        advance(Duration.ofHours(1));

        exhaust("user:ann");
        assertThat(limiter.tryAcquire("user:ann").permitted()).isFalse();
    }

    @Test
    void roundsTheRetryDelayUpToWholeSeconds() {
        exhaust("user:ann");
        advance(Duration.ofMillis(9_500));

        var rejected = limiter.tryAcquire("user:ann");

        assertThat(rejected.retryAfterSeconds()).isEqualTo(1);
    }

    @Test
    void forgetsClientsThatAreIdleForAWholePeriod() {
        for (var client = 0; client < 1000; client++) {
            limiter.tryAcquire("ip:" + client);
        }
        advance(Duration.ofSeconds(31));

        for (var request = 0; request < 1024; request++) {
            limiter.tryAcquire("user:active");
        }

        assertThat(limiter.trackedClients()).isEqualTo(1);
    }

    @Test
    void keepsClientsThatHaveNotRecoveredYet() {
        exhaust("user:ann");
        for (var request = 0; request < 1100; request++) {
            limiter.tryAcquire("user:bob");
        }

        assertThat(limiter.tryAcquire("user:ann").permitted()).isFalse();
    }

    @Test
    void rejectsAnInvalidConfiguration() {
        assertThatThrownBy(() -> new InMemoryRateLimiter(0, Duration.ofSeconds(1)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("prefab.rate-limit.capacity");
        assertThatThrownBy(() -> new InMemoryRateLimiter(1, Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("prefab.rate-limit.refill-period");
    }

    private void exhaust(String key) {
        for (var request = 0; request < 3; request++) {
            limiter.tryAcquire(key);
        }
    }

    private void advance(Duration duration) {
        clock.addAndGet(duration.toNanos());
    }
}
