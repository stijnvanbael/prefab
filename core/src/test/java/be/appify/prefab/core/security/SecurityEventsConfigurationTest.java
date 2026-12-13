package be.appify.prefab.core.security;

import be.appify.prefab.core.logging.LogCapture;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityEventsConfigurationTest {
    private static final RequestTarget TARGET = new RequestTarget("Order", "getById");

    private LogCapture log;
    private LogCapture eventLog;

    @BeforeEach
    void captureLogs() {
        log = LogCapture.of(SecurityEventsConfiguration.class);
        eventLog = LogCapture.of(DefaultSecurityEvents.LOGGER_NAME);
    }

    @AfterEach
    void releaseLogs() {
        log.close();
        eventLog.close();
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(SecurityEventsConfiguration.class));

    @Test
    void isOnByDefault() {
        runner.run(context -> assertThat(context).hasSingleBean(SecurityEvents.class));
    }

    @Test
    void saysThatPseudonymsAreNotStableWithoutAKey() {
        runner.run(context -> assertThat(log.messages()).anyMatch(message -> message.contains("pseudonym-key")));
    }

    @Test
    void staysSilentWhenAKeyIsSet() {
        runner.withPropertyValues("prefab.security.events.pseudonym-key=secret")
                .run(context -> assertThat(log.messages()).noneMatch(message -> message.contains("pseudonym-key")));
    }

    @Test
    void canBeTurnedOff() {
        runner.withPropertyValues("prefab.security.events.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(SecurityEvents.class));
    }

    @Test
    void keepsTheRecorderOfTheApplication() {
        var own = SecurityEvents.none();

        runner.withBean(SecurityEvents.class, () -> own)
                .run(context -> assertThat(context.getBean(SecurityEvents.class)).isSameAs(own));
    }

    @Test
    void countsEventsInTheMeterRegistryOfTheApplication() {
        var registry = new SimpleMeterRegistry();

        runner.withBean(MeterRegistry.class, () -> registry).run(context -> {
            context.getBean(SecurityEvents.class).rejected(SecurityEventType.NOT_FOUND, TARGET, "ip:1");

            assertThat(registry.get("prefab.security.events").tags("type", "not-found").counter().count())
                    .isEqualTo(1);
        });
    }

    @Test
    void worksWhenMicrometerIsNotOnTheClasspath() {
        runner.withClassLoader(new FilteredClassLoader(MeterRegistry.class)).run(context -> {
            assertThat(context).hasNotFailed();

            context.getBean(SecurityEvents.class).rejected(SecurityEventType.NOT_FOUND, TARGET, "ip:1");
        });
    }

    @Test
    void worksWithoutAMeterRegistryBean() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();

            context.getBean(SecurityEvents.class).rejected(SecurityEventType.NOT_FOUND, TARGET, "ip:1");
        });
    }
}
