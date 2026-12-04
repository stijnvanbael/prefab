package be.appify.prefab.core.pubsub;

import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.messaging.EventRegistryCustomizer;
import be.appify.prefab.core.messaging.PrefabRegistryConfiguration;
import be.appify.prefab.core.spring.EnablePrefab;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.support.DefaultConversionService;

import static be.appify.prefab.core.pubsub.StartupFailures.startExpectingFailure;
import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class PubSubStartupDiagnosticsTest {

    @Test
    void missingGcpProjectId(CapturedOutput output) {
        startExpectingFailure(PubSubWithoutProjectId.class, "spring.application.name=test-app");

        assertThat(output)
                .contains("The property spring.cloud.gcp.project-id is not set")
                .contains("Set spring.cloud.gcp.project-id");
    }

    @Test
    void missingPubSubBeans(CapturedOutput output) {
        startExpectingFailure(PubSubWithoutProject.class,
                "spring.application.name=test-app",
                "spring.cloud.gcp.project-id=test-project");

        assertThat(output)
                .contains("Prefab needs a Google Cloud Pub/Sub bean, but Spring Cloud GCP did not create it")
                .contains("spring.cloud.gcp.pubsub.emulator-host");
    }

    @Configuration(proxyBeanMethods = false)
    @EnablePrefab
    @Import(Infrastructure.class)
    @ImportAutoConfiguration({PrefabRegistryConfiguration.class, PubSubConfiguration.class})
    static class PubSubWithoutProject {
        @Bean
        EventRegistryCustomizer events() {
            return registry -> registry.register("orders", JsonFormat.class);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnablePrefab
    @Import({Infrastructure.class, PubSubUtil.class})
    static class PubSubWithoutProjectId {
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
