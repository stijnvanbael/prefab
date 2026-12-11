package be.appify.prefab.core.owner;

import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class OwnerConfigurationTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(CoreMarker.class)
            .withConfiguration(AutoConfigurations.of(OwnerConfiguration.class));

    @Test
    void withoutAProvider_registersOneThatResolvesNoOwnerSoNothingIsVisible() {
        runner.run(context -> {
            var provider = context.getBean(OwnerContextProvider.class);

            assertThat(provider.currentOwnerId()).isEmpty();
            assertThat(provider.scope(List.of("ROLE_ADMIN"))).isEqualTo(OwnerScope.none());
        });
    }

    @Test
    void withAProvider_keepsIt() {
        runner.withUserConfiguration(CustomProvider.class).run(context -> {
            assertThat(context).hasSingleBean(OwnerContextProvider.class);
            assertThat(context.getBean(OwnerContextProvider.class).currentOwnerId()).contains("custom");
        });
    }

    @Configuration
    static class CoreMarker {
        @Bean
        PrefabCoreConfiguration prefabCoreConfiguration() {
            return new PrefabCoreConfiguration();
        }
    }

    @Configuration
    static class CustomProvider {
        @Bean
        OwnerContextProvider custom() {
            return () -> Optional.of("custom");
        }
    }
}
