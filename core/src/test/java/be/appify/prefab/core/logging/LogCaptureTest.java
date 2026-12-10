package be.appify.prefab.core.logging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;

class LogCaptureTest {
    @Test
    void capturesTheMessagesAndLevelsOfTheLogger() {
        var log = LoggerFactory.getLogger(LogCaptureTest.class);

        try (var capture = LogCapture.of(LogCaptureTest.class)) {
            log.error("expected failure {}", 42, new IllegalStateException("boom"));

            assertThat(capture.messages()).containsExactly("expected failure 42");
            assertThat(capture.events()).singleElement()
                    .satisfies(event -> assertThat(event.getLevel()).isEqualTo(Level.ERROR));
        }
    }

    @Test
    void keepsTheEventsOutOfTheParentAppenders() {
        var logger = (Logger) LoggerFactory.getLogger(LogCaptureTest.class);
        var wasAdditive = logger.isAdditive();

        try (var capture = LogCapture.of(LogCaptureTest.class)) {
            assertThat(logger.isAdditive()).isFalse();
            assertThat(capture.events()).isEmpty();
        }

        assertThat(logger.isAdditive()).isEqualTo(wasAdditive);
    }

    @Test
    void givesTheLoggerBackItsLevelWhenClosed() {
        var logger = (Logger) LoggerFactory.getLogger("be.appify.prefab.core.logging.restore");
        logger.setLevel(Level.WARN);

        LogCapture.of(logger.getName()).close();

        assertThat(logger.getLevel()).isEqualTo(Level.WARN);
        logger.setLevel(null);
    }
}
