package be.appify.prefab.example.showcase.support;

import be.appify.prefab.core.logging.LogCapture;
import ch.qos.logback.classic.Level;
import io.github.wimdeblauwe.errorhandlingspringbootstarter.AlwaysLogLoggingServiceFilter;
import io.github.wimdeblauwe.errorhandlingspringbootstarter.ApiErrorResponse;
import io.github.wimdeblauwe.errorhandlingspringbootstarter.ErrorHandlingProperties;
import io.github.wimdeblauwe.errorhandlingspringbootstarter.LoggingService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Documents the error logging that the showcase recommends to applications: a client error is one warning line, a
 * server error keeps its stack trace. Tests send invalid requests on purpose, so a stack trace for every 4xx would bury
 * the output of the failures that matter.
 */
class ErrorLoggingConfigurationTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(ErrorHandling.class);

    @Test
    void aClientErrorIsOneWarningLineWithoutStackTrace() {
        runner.run(context -> {
            var service = loggingService(context.getBean(ErrorHandlingProperties.class));

            try (var log = LogCapture.of(LoggingService.class)) {
                service.logException(
                        new ApiErrorResponse(HttpStatus.NOT_FOUND, "NOT_FOUND", "Product was not found"),
                        new IllegalArgumentException("Product was not found"));

                assertThat(log.events()).singleElement().satisfies(event -> {
                    assertThat(event.getLevel()).isEqualTo(Level.WARN);
                    assertThat(event.getFormattedMessage()).isEqualTo("Product was not found");
                    assertThat(event.getThrowableProxy()).isNull();
                });
            }
        });
    }

    @Test
    void aServerErrorIsAnErrorWithItsStackTrace() {
        runner.run(context -> {
            var service = loggingService(context.getBean(ErrorHandlingProperties.class));

            try (var log = LogCapture.of(LoggingService.class)) {
                service.logException(
                        new ApiErrorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL", "Something went wrong"),
                        new IllegalStateException("database is down"));

                assertThat(log.events()).singleElement().satisfies(event -> {
                    assertThat(event.getLevel()).isEqualTo(Level.ERROR);
                    assertThat(event.getThrowableProxy()).isNotNull();
                    assertThat(event.getThrowableProxy().getMessage()).isEqualTo("database is down");
                });
            }
        });
    }

    private static LoggingService loggingService(ErrorHandlingProperties properties) {
        return new LoggingService(properties, new AlwaysLogLoggingServiceFilter());
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(ErrorHandlingProperties.class)
    static class ErrorHandling {
    }
}
