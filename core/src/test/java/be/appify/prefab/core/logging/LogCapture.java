package be.appify.prefab.core.logging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.util.List;
import org.slf4j.LoggerFactory;

/**
 * Captures the events of one logger for the duration of a test and keeps them out of the console.
 * <p>
 * Use it in a failure-injection test, where the code under test logs an error on purpose: the test then asserts the
 * message where it carries meaning, and the build log stays free of expected stack traces. Only the named logger is
 * affected. The root logger and every other logger keep writing, so an unexpected exception is still visible.
 * <pre>{@code
 * try (var log = LogCapture.of(KafkaConfiguration.class)) {
 *     recoverer.accept(record, failure);
 *     assertThat(log.messages()).anyMatch(message -> message.contains("Sending to DLT"));
 * }
 * }</pre>
 */
public final class LogCapture implements AutoCloseable {
    private final Logger logger;
    private final Level previousLevel;
    private final boolean previousAdditive;
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    private LogCapture(Logger logger) {
        this.logger = logger;
        this.previousLevel = logger.getLevel();
        this.previousAdditive = logger.isAdditive();
        appender.start();
        logger.addAppender(appender);
        // Not additive: the events go to this capture only, not to the console appender of the parent loggers.
        logger.setAdditive(false);
    }

    /**
     * Starts capturing the events of the logger of the given type.
     *
     * @param type the class that owns the logger
     * @return the running capture, to be closed at the end of the test
     */
    public static LogCapture of(Class<?> type) {
        return of(type.getName());
    }

    /**
     * Starts capturing the events of the logger with the given name.
     *
     * @param loggerName the name of the logger, for example a package prefix or a class name
     * @return the running capture, to be closed at the end of the test
     */
    public static LogCapture of(String loggerName) {
        return new LogCapture((Logger) LoggerFactory.getLogger(loggerName));
    }

    /**
     * Returns the captured events in the order they were logged.
     *
     * @return a snapshot of the events
     */
    public List<ILoggingEvent> events() {
        return List.copyOf(appender.list);
    }

    /**
     * Returns the formatted messages of the captured events, without level or stack trace.
     *
     * @return the messages in the order they were logged
     */
    public List<String> messages() {
        return appender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }

    /** Stops capturing and gives the logger back its earlier level and console output. */
    @Override
    public void close() {
        logger.detachAppender(appender);
        appender.stop();
        logger.setLevel(previousLevel);
        logger.setAdditive(previousAdditive);
    }
}
