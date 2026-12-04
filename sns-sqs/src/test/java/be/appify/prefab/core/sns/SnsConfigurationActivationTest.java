package be.appify.prefab.core.sns;

import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import io.awspring.cloud.sns.core.SnsTemplate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class SnsConfigurationActivationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner();

    @Test
    @DisplayName("does not activate without PrefabCoreConfiguration")
    void configuration_withoutPrefabCore_isInactive() {
        runner.withConfiguration(AutoConfigurations.of(SnsConfiguration.class))
                .run(context -> assertThat(context).doesNotHaveBean(SnsConfiguration.class));
    }

    @Test
    @DisplayName("does not activate when its library is not on the classpath")
    void configuration_withoutLibrary_isInactive() {
        runner.withUserConfiguration(CoreMarker.class)
                .withClassLoader(new FilteredClassLoader(SnsTemplate.class))
                .withConfiguration(AutoConfigurations.of(SnsConfiguration.class))
                .run(context -> assertThat(context).doesNotHaveBean(SnsConfiguration.class));
    }

    @Configuration(proxyBeanMethods = false)
    static class CoreMarker {
        @Bean
        PrefabCoreConfiguration prefabCoreConfiguration() {
            return new PrefabCoreConfiguration();
        }
    }
}
