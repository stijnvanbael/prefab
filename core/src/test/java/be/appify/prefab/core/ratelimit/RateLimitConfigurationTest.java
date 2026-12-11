package be.appify.prefab.core.ratelimit;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitConfigurationTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RateLimitConfiguration.class));

    @Test
    void isOffByDefault() {
        runner.run(context -> assertThat(context).doesNotHaveBean(RateLimiter.class));
    }

    @Test
    void registersAnInMemoryLimiterWhenEnabled() {
        runner.withPropertyValues("prefab.rate-limit.enabled=true")
                .run(context -> assertThat(context).hasSingleBean(InMemoryRateLimiter.class));
    }

    @Test
    void allowsOneHundredRequestsPerMinuteByDefault() {
        runner.withPropertyValues("prefab.rate-limit.enabled=true").run(context -> {
            var limiter = context.getBean(RateLimiter.class);

            var permitted = java.util.stream.IntStream.range(0, 101)
                    .filter(request -> limiter.tryAcquire("ip:1").permitted()).count();

            assertThat(permitted).isEqualTo(100);
        });
    }

    @Test
    void readsTheCapacityAndTheRefillPeriod() {
        runner.withPropertyValues("prefab.rate-limit.enabled=true", "prefab.rate-limit.capacity=1",
                "prefab.rate-limit.refill-period=2m").run(context -> {
            var limiter = context.getBean(RateLimiter.class);

            limiter.tryAcquire("ip:1");

            assertThat(limiter.tryAcquire("ip:1").retryAfter()).isCloseTo(Duration.ofMinutes(2),
                    Duration.ofSeconds(1));
        });
    }

    @Test
    void yieldsToTheLimiterOfTheApplication() {
        RateLimiter own = key -> RateLimitDecision.allowed();

        runner.withPropertyValues("prefab.rate-limit.enabled=true").withBean(RateLimiter.class, () -> own)
                .run(context -> assertThat(context.getBean(RateLimiter.class)).isSameAs(own));
    }
}
