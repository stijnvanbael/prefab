package be.appify.prefab.test;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.support.SpringFactoriesLoader;

import static org.assertj.core.api.Assertions.assertThat;

class PrefabTestEnvironmentPostProcessorTest {

    @Test
    @DisplayName("isRegisteredAsEnvironmentPostProcessor")
    void isRegisteredAsEnvironmentPostProcessor() {
        var processors = SpringFactoriesLoader.loadFactoryNames(
                EnvironmentPostProcessor.class, getClass().getClassLoader());

        assertThat(processors).contains(PrefabTestEnvironmentPostProcessor.class.getName());
    }

    @Test
    @DisplayName("defaults_givenNoApplicationConfiguration_usesFastRetries")
    void defaults_givenNoApplicationConfiguration_usesFastRetries() {
        try (var context = application().run()) {
            assertThat(context.getEnvironment().getProperty("prefab.dlt.retries.minimum-backoff-ms"))
                    .isEqualTo("10");
        }
    }

    @Test
    @DisplayName("defaults_givenApplicationValues_keepsTheApplicationValues")
    void defaults_givenApplicationValues_keepsTheApplicationValues() {
        try (var context = application().run(
                "--prefab.dlt.retries.minimum-backoff-ms=250",
                "--prefab.test.schema-registry.enabled=false")) {
            var environment = context.getEnvironment();

            assertThat(environment.getProperty("prefab.dlt.retries.minimum-backoff-ms")).isEqualTo("250");
            assertThat(environment.getProperty("prefab.test.schema-registry.enabled")).isEqualTo("false");
        }
    }

    @Test
    @DisplayName("defaults_givenAvroAndKafkaOnTheClasspath_enablesTheSchemaRegistry")
    void defaults_givenAvroAndKafkaOnTheClasspath_enablesTheSchemaRegistry() {
        var defaults = PrefabTestEnvironmentPostProcessor.defaults(className -> true);

        assertThat(defaults).containsEntry("prefab.test.schema-registry.enabled", "true");
    }

    @Test
    @DisplayName("defaults_givenAvroWithoutKafka_leavesTheSchemaRegistryOff")
    void defaults_givenAvroWithoutKafka_leavesTheSchemaRegistryOff() {
        var defaults = PrefabTestEnvironmentPostProcessor.defaults(className -> className.contains(".avro."));

        assertThat(defaults).doesNotContainKey("prefab.test.schema-registry.enabled");
    }

    @Test
    @DisplayName("defaults_givenKafkaWithoutAvro_leavesTheSchemaRegistryOff")
    void defaults_givenKafkaWithoutAvro_leavesTheSchemaRegistryOff() {
        var defaults = PrefabTestEnvironmentPostProcessor.defaults(className -> className.contains(".kafka."));

        assertThat(defaults).doesNotContainKey("prefab.test.schema-registry.enabled");
    }

    @Test
    @DisplayName("defaults_doNotTouchFlywayConfiguration")
    void defaults_doNotTouchFlywayConfiguration() {
        Map<String, Object> defaults = PrefabTestEnvironmentPostProcessor.defaults(className -> true);

        assertThat(List.copyOf(defaults.keySet())).noneMatch(key -> key.contains("flyway"));
    }

    private static SpringApplicationBuilder application() {
        return new SpringApplicationBuilder(EmptyConfiguration.class).web(WebApplicationType.NONE);
    }

    @Configuration(proxyBeanMethods = false)
    static class EmptyConfiguration {
    }
}
