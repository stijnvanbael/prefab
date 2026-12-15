package be.appify.prefab.core.messaging;

import be.appify.prefab.core.api.GeneratedCodeSupport;
import be.appify.prefab.core.domain.MessageLineage.CheckedRunnable;
import io.micrometer.observation.transport.Kind;
import io.micrometer.observation.transport.ReceiverContext;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;

/**
 * The transport headers of the message that is being handled on this thread, so that the observation of a generated
 * consumer can continue the trace of the publisher.
 *
 * <p>Every generated consumer handles a message inside {@code MessageLineage.runWithIncoming(headers, ...)} with the
 * Kafka headers, Pub/Sub attributes or SNS/SQS message attributes of the message, which binds them here. The generated
 * {@code prefab.event.consume} observation is created with {@link #receiverContext()}; the application's tracing
 * bridge (when it has one) extracts the parent from those headers with its configured propagator. A handler that is
 * not running for a message, or a message without trace context, yields an empty carrier and a new trace.
 */
@GeneratedCodeSupport
public final class IncomingMessage {
    private static final ThreadLocal<Map<String, ?>> CURRENT = new ThreadLocal<>();

    private IncomingMessage() {
    }

    /**
     * Runs an operation with the headers of the message it handles bound to the thread.
     *
     * @param headers
     *         the transport headers of the message
     * @param operation
     *         the handling of the message
     * @param <E>
     *         checked exception type
     * @throws E
     *         if the operation fails
     */
    public static <E extends Exception> void runWith(Map<String, ?> headers, CheckedRunnable<E> operation) throws E {
        var previous = CURRENT.get();
        CURRENT.set(headers == null ? Map.of() : headers);
        try {
            operation.run();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    /**
     * Creates the context of a consume observation for the message being handled.
     *
     * @return a receiver context whose carrier holds the headers of the current message, empty without one
     */
    public static ReceiverContext<Map<String, ?>> receiverContext() {
        var context = new ReceiverContext<Map<String, ?>>(IncomingMessage::header, Kind.CONSUMER);
        context.setCarrier(current());
        return context;
    }

    private static Map<String, ?> current() {
        var headers = CURRENT.get();
        return headers == null ? Map.of() : headers;
    }

    /** Looks a header up case-insensitively: brokers differ in how they keep the case of header names. */
    private static String header(Map<String, ?> headers, String name) {
        if (headers == null) {
            return null;
        }
        return headers.entrySet().stream()
                .filter(entry -> name.equalsIgnoreCase(entry.getKey()))
                .map(Map.Entry::getValue)
                .filter(Objects::nonNull)
                .map(IncomingMessage::stringValue)
                .findFirst()
                .orElse(null);
    }

    private static String stringValue(Object value) {
        if (value instanceof byte[] bytes) {
            return new String(bytes, StandardCharsets.UTF_8);
        }
        if (value instanceof Iterable<?> values) {
            var iterator = values.iterator();
            return iterator.hasNext() ? stringValue(iterator.next()) : "";
        }
        return value.toString();
    }
}
