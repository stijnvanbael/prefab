package be.appify.prefab.core.internal;

import be.appify.prefab.core.problem.BadRequestException;
import be.appify.prefab.core.service.InputLimits;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InputLimitsConfigurationTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(InputLimitsConfiguration.class));

    @Test
    void allowsTwoHundredFiftySixCharactersByDefault() {
        runner.run(context -> {
            var limits = context.getBean(InputLimits.class);

            assertThatCode(() -> limits.requireSearchText("q", "x".repeat(256))).doesNotThrowAnyException();
            assertThatThrownBy(() -> limits.requireSearchText("q", "x".repeat(257)))
                    .isInstanceOf(BadRequestException.class);
        });
    }

    @Test
    void readsTheConfiguredMaximum() {
        runner.withPropertyValues("prefab.input.max-search-length=20").run(context -> {
            var limits = context.getBean(InputLimits.class);

            assertThatCode(() -> limits.requireSearchText("q", "x".repeat(20))).doesNotThrowAnyException();
            assertThatThrownBy(() -> limits.requireSearchText("q", "x".repeat(21)))
                    .isInstanceOf(BadRequestException.class);
        });
    }
}
