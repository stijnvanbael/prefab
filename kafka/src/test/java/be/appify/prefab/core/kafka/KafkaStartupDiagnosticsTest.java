package be.appify.prefab.core.kafka;

import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.messaging.EventRegistryCustomizer;
import be.appify.prefab.core.messaging.PrefabRegistryConfiguration;
import be.appify.prefab.core.spring.EnablePrefab;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.support.DefaultConversionService;

import static be.appify.prefab.core.kafka.StartupFailures.startExpectingFailure;
import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class KafkaStartupDiagnosticsTest {

    @Test
    void missingApplicationName(CapturedOutput output) {
        startExpectingFailure(KafkaWithoutApplicationName.class);

        assertThat(output)
                .contains("The property spring.application.name is not set")
                .contains("Set spring.application.name in application.yml");
    }

    @Test
    void unknownNonRetryableException(CapturedOutput output) {
        startExpectingFailure(KafkaWithoutApplicationName.class,
                "spring.application.name=test-app",
                "prefab.dlt.non-retryable-exceptions=com.acme.DoesNotExist");

        assertThat(output)
                .contains("The class [com.acme.DoesNotExist] could not be loaded")
                .contains("prefab.dlt.non-retryable-exceptions")
                .contains("fully qualified name");
    }

    @Configuration(proxyBeanMethods = false)
    @EnablePrefab
    @Import(Infrastructure.class)
    @ImportAutoConfiguration({KafkaAutoConfiguration.class, PrefabRegistryConfiguration.class,
            KafkaConfiguration.class})
    static class KafkaWithoutApplicationName {
        @Bean
        EventRegistryCustomizer events() {
            return registry -> registry.register("orders", JsonFormat.class);
        }
    }

    /** The Spring Boot infrastructure that Prefab expects from a web application. */
    @Configuration(proxyBeanMethods = false)
    @ImportAutoConfiguration({JacksonAutoConfiguration.class, PropertyPlaceholderAutoConfiguration.class})
    static class Infrastructure {
        @Bean
        ConversionService conversionService() {
            return new DefaultConversionService();
        }
    }
}
