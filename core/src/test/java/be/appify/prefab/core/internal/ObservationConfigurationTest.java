package be.appify.prefab.core.internal;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class ObservationConfigurationTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ObservationConfiguration.class));

    @Test
    void registersARegistryThatObservesWithoutHandlersWhenTheApplicationHasNone() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(ObservationRegistry.class);
            var registry = context.getBean(ObservationRegistry.class);

            var result = Observation.createNotStarted("prefab.test", registry).observe(() -> "done");

            assertThat(result).isEqualTo("done");
            assertThat(registry.getCurrentObservation()).isNull();
        });
    }

    @Test
    void keepsTheRegistryOfTheApplication() {
        var applicationRegistry = ObservationRegistry.create();

        runner.withBean(ObservationRegistry.class, () -> applicationRegistry)
                .run(context -> assertThat(context.getBean(ObservationRegistry.class))
                        .isSameAs(applicationRegistry));
    }
}
