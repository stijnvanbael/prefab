package be.appify.prefab.streams.tracing;

import be.appify.prefab.core.domain.MessageLineageHeaders;
import java.util.List;

/**
 * Names and encoding of the record headers that carry message tracing information.
 *
 * <p>A message ID identifies a message that was published to a topic. Correlation IDs are the IDs of the messages
 * a message derives from; the header is absent when a message does not originate from another message.
 */
public final class MessageTracing {
    /** Header holding the ID of a published message. */
    public static final String MESSAGE_ID_HEADER = MessageLineageHeaders.MESSAGE_ID;

    /** Header holding the comma-separated IDs of the messages that contributed to a message. */
    public static final String CORRELATION_IDS_HEADER = MessageLineageHeaders.CORRELATION_IDS;

    private MessageTracing() {
    }

    /**
     * Encodes correlation IDs as a header value.
     *
     * @param correlationIds the IDs to encode
     * @return the header value
     */
    public static String encode(List<String> correlationIds) {
        return MessageLineageHeaders.encode(correlationIds);
    }

    /**
     * Decodes a correlation IDs header value.
     *
     * @param headerValue the header value, may be null
     * @return the IDs; empty when the header is absent or blank
     */
    public static List<String> decode(String headerValue) {
        return MessageLineageHeaders.decode(headerValue);
    }

    /**
     * Merges correlation IDs, dropping duplicates and keeping the most recent IDs when the result exceeds the cap.
     *
     * @param first  IDs, oldest first
     * @param second IDs that come after the first ones
     * @param max    the maximum number of IDs to keep
     * @return the merged IDs, oldest first
     */
    public static List<String> union(List<String> first, List<String> second, int max) {
        return MessageLineageHeaders.union(first, second, max);
    }
}
