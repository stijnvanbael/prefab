package be.appify.prefab.core.domain;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.MDC;
import be.appify.prefab.core.api.Implementable;
import be.appify.prefab.core.messaging.IncomingMessage;

/**
 * Provides the current message lineage and scopes it around request or event handling.
 *
 * <p>Enable transport propagation with {@code prefab.lineage.enabled=true}. When disabled, context
 * scopes are no-ops and publishers add no lineage headers.
 */
public final class MessageLineage {
    /** MDC key for the current message ID. */
    public static final String MDC_MESSAGE_ID = "prefab.messageId";

    /** MDC key for the current correlation IDs. */
    public static final String MDC_CORRELATION_IDS = "prefab.correlationIds";

    private static final ThreadLocal<Context> CURRENT = new ThreadLocal<>();

    private final boolean enabled;

    /**
     * Creates the configured lineage service.
     *
     * @param enabled whether lineage propagation is enabled
     */
    public MessageLineage(boolean enabled) {
        this.enabled = enabled;
    }

    /**
     * Returns whether message lineage propagation is enabled.
     *
     * @return {@code true} when enabled
     */
    public boolean enabled() {
        return enabled;
    }

    /**
     * Returns the current message ID, if a request or event is being handled.
     *
     * @return the current message ID
     */
    public Optional<String> currentMessageId() {
        return Optional.ofNullable(CURRENT.get()).map(Context::messageId);
    }

    /**
     * Returns the correlation IDs received with the current request or event.
     *
     * @return the current correlation IDs
     */
    public List<String> currentCorrelationIds() {
        return Optional.ofNullable(CURRENT.get()).map(Context::correlationIds).orElseGet(List::of);
    }

    /**
     * Returns the current lineage context.
     *
     * @return the context, or empty when handling work without a message cause
     */
    public Optional<Context> current() {
        return Optional.ofNullable(CURRENT.get());
    }

    /**
     * Creates a context from transport headers. A missing message ID is assigned a random ID for
     * this processing attempt; it is not written back to the consumed message.
     *
     * @param headers transport headers
     * @return the incoming context
     */
    public Context contextFromHeaders(Map<String, ?> headers) {
        var messageId = headerValue(headers, MessageLineageHeaders.MESSAGE_ID)
                .filter(value -> !value.isBlank())
                .orElseGet(() -> UUID.randomUUID().toString());
        var correlationIds = headerValue(headers, MessageLineageHeaders.CORRELATION_IDS)
                .map(MessageLineageHeaders::decode)
                .orElseGet(List::of);
        return new Context(messageId, correlationIds);
    }

    /**
     * Builds metadata for one newly published event or outgoing request. The outgoing message gets
     * a new ID and correlates to the current message, if one exists.
     *
     * @return outgoing transport headers; correlation metadata is absent without a current cause
     */
    public Map<String, String> outgoingHeaders() {
        if (!enabled) {
            return Map.of();
        }
        var headers = new HashMap<String, String>();
        headers.put(MessageLineageHeaders.MESSAGE_ID, UUID.randomUUID().toString());
        currentMessageId().ifPresent(messageId ->
                headers.put(MessageLineageHeaders.CORRELATION_IDS, MessageLineageHeaders.encode(List.of(messageId))));
        return Map.copyOf(headers);
    }

    /**
     * Runs an operation with the supplied context bound and mirrored to the logging MDC.
     *
     * @param context context to bind
     * @param operation operation to run
     * @param <E> checked exception type
     * @throws E if the operation fails
     */
    public <E extends Exception> void runWith(Context context, CheckedRunnable<E> operation) throws E {
        if (!enabled) {
            operation.run();
            return;
        }
        var previous = CURRENT.get();
        var previousMessageId = MDC.get(MDC_MESSAGE_ID);
        var previousCorrelationIds = MDC.get(MDC_CORRELATION_IDS);
        CURRENT.set(context);
        MDC.put(MDC_MESSAGE_ID, context.messageId());
        setMdc(MDC_CORRELATION_IDS, context.correlationIds().isEmpty()
                ? null
                : MessageLineageHeaders.encode(context.correlationIds()));
        try {
            operation.run();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
            setMdc(MDC_MESSAGE_ID, previousMessageId);
            setMdc(MDC_CORRELATION_IDS, previousCorrelationIds);
        }
    }

    /**
     * Runs an operation with context from incoming transport headers. The headers are also bound to the thread for
     * tracing, whether or not lineage is enabled, so that the observation of a consumer can continue the trace of the
     * publisher (see {@link IncomingMessage}).
     *
     * @param headers incoming transport headers
     * @param operation operation to run
     * @param <E> checked exception type
     * @throws E if the operation fails
     */
    public <E extends Exception> void runWithIncoming(Map<String, ?> headers, CheckedRunnable<E> operation) throws E {
        IncomingMessage.runWith(headers, () -> {
            if (enabled) {
                runWith(contextFromHeaders(headers), operation);
            } else {
                operation.run();
            }
        });
    }

    /**
     * Captures the current context for execution on an application-controlled executor.
     *
     * @param operation the work to execute
     * @return a context-propagating operation
     */
    public Runnable propagate(Runnable operation) {
        var context = CURRENT.get();
        return !enabled || context == null ? operation : () -> runWith(context, operation::run);
    }

    private static Optional<String> headerValue(Map<String, ?> headers, String name) {
        if (headers == null) {
            return Optional.empty();
        }
        return headers.entrySet().stream()
                .filter(entry -> name.equalsIgnoreCase(entry.getKey()))
                .map(Map.Entry::getValue)
                .filter(Objects::nonNull)
                .map(MessageLineage::stringValue)
                .findFirst();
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

    private static void setMdc(String key, String value) {
        if (value == null) {
            MDC.remove(key);
        } else {
            MDC.put(key, value);
        }
    }

    /** Immutable lineage of the message currently being handled. */
    public record Context(String messageId, List<String> correlationIds) {
        /** Creates a context with an immutable correlation ID list. */
        public Context {
            if (messageId == null || messageId.isBlank()) {
                throw new IllegalArgumentException("Message ID must not be blank");
            }
            correlationIds = List.copyOf(correlationIds);
        }
    }

    /** Operation that can throw a checked exception. */
    @FunctionalInterface
    @Implementable
    public interface CheckedRunnable<E extends Exception> {
        /** Runs the operation. */
        void run() throws E;
    }
}
