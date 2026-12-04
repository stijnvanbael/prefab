package be.appify.prefab.core.diagnostics;

import be.appify.prefab.core.domain.DomainEventPublisher;
import be.appify.prefab.core.spring.EnablePrefab;
import be.appify.prefab.core.tenant.TenantContextProvider;
import java.util.Optional;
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

import static be.appify.prefab.core.diagnostics.StartupFailures.startExpectingFailure;
import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class StartupDiagnosticsTest {

    @Test
    void prefabNotEnabled(CapturedOutput output) {
        startExpectingFailure(PrefabNotEnabled.class);

        assertThat(output)
                .contains("Prefab is not enabled")
                .contains(DomainEventPublisher.class.getName())
                .contains("Add @EnablePrefab to your @SpringBootApplication class");
    }

    @Test
    void severalTenantContextProviders(CapturedOutput output) {
        startExpectingFailure(TwoTenantProviders.class);

        assertThat(output)
                .contains("Multi-tenancy needs exactly one TenantContextProvider")
                .contains("firstProvider")
                .contains("secondProvider")
                .contains("mark the one to use as @Primary");
    }

    @Test
    void originalExceptionStaysAvailableWithDebugLogging(CapturedOutput output) {
        startExpectingFailure(PrefabNotEnabled.class,
                "logging.level.org.springframework.boot.diagnostics.LoggingFailureAnalysisReporter=DEBUG");

        assertThat(output)
                .contains("Application failed to start due to an exception")
                .contains("NoSuchBeanDefinitionException");
    }

    @Configuration(proxyBeanMethods = false)
    static class PrefabNotEnabled {
        @Bean
        Object needsPublisher(DomainEventPublisher publisher) {
            return publisher;
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnablePrefab
    @Import(Infrastructure.class)
    static class TwoTenantProviders {
        @Bean
        TenantContextProvider firstProvider() {
            return () -> Optional.of("a");
        }

        @Bean
        TenantContextProvider secondProvider() {
            return () -> Optional.of("b");
        }

        @Bean
        Object consumer(TenantContextProvider provider) {
            return provider;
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
