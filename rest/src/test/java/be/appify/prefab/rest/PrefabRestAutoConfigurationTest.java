package be.appify.prefab.rest;

import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationConfigurationCustomizer;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class PrefabRestAutoConfigurationTest {
    @Test
    void registersRestMappingsOnlyWhenPrefabCoreIsEnabled() {
        new ApplicationContextRunner()
                .withUserConfiguration(PrefabCoreConfiguration.class)
                .withBean(JsonMapper.class, () -> JsonMapper.builder().build())
                .withConfiguration(AutoConfigurations.of(PrefabRestAutoConfiguration.class))
                .run(context -> {
                    assertThat(context).hasSingleBean(PrefabProblemExceptionHandler.class);
                    assertThat(context).hasSingleBean(ValidationConfigurationCustomizer.class);
                });

        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(PrefabRestAutoConfiguration.class))
                .run(context -> {
                    assertThat(context).doesNotHaveBean(PrefabProblemExceptionHandler.class);
                    assertThat(context).doesNotHaveBean(ValidationConfigurationCustomizer.class);
                });
    }
}
