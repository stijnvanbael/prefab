package be.appify.prefab.core.domain;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * The transport-neutral header names and encoding used for message lineage.
 *
 * <p>These names are shared with Prefab Streams. They are metadata and never part of an event payload.
 */
public final class MessageLineageHeaders {

    /** Header holding the ID of a published message. */
    public static final String MESSAGE_ID = "prefab-message-id";

    /** Header holding the comma-separated IDs of messages that caused a published message. */
    public static final String CORRELATION_IDS = "prefab-correlation-ids";

    private static final String SEPARATOR = ",";

    private MessageLineageHeaders() {
    }

    /**
     * Encodes correlation IDs as a single header value.
     *
     * @param correlationIds the IDs
     * @return the encoded value
     */
    public static String encode(List<String> correlationIds) {
        return String.join(SEPARATOR, correlationIds);
    }

    /**
     * Decodes the correlation IDs header.
     *
     * @param headerValue the header value, or {@code null}
     * @return the IDs, empty when the header is absent or blank
     */
    public static List<String> decode(String headerValue) {
        if (headerValue == null || headerValue.isBlank()) {
            return List.of();
        }

        return Arrays.stream(headerValue.split(SEPARATOR))
                .map(String::strip)
                .filter(id -> !id.isEmpty())
                .toList();
    }

    /**
     * Supplies an internal ID when a received message has none, without modifying its source metadata.
     *
     * @param headers received string headers
     * @return the headers with a message ID
     */
    public static Map<String, String> withMessageId(Map<String, String> headers) {
        return withMessageId(headers, "", "");
    }

    /**
     * Supplies a deterministic internal ID from a broker-assigned identity, or a random ID when absent.
     * Existing lineage IDs take precedence and source metadata is never modified.
     *
     * @param headers received string headers
     * @param namespace transport-specific namespace for the broker identity
     * @param brokerMessageId broker-assigned message ID, which may be absent
     * @return the headers with a message ID
     */
    public static Map<String, String> withMessageId(Map<String, String> headers, String namespace, String brokerMessageId) {
        var existing = headers.entrySet().stream()
                .filter(entry -> MESSAGE_ID.equalsIgnoreCase(entry.getKey()))
                .map(Map.Entry::getValue)
                .anyMatch(value -> value != null && !value.isBlank());
        if (existing) {
            return Map.copyOf(headers);
        }
        var copy = new HashMap<>(headers);
        copy.keySet().removeIf(MESSAGE_ID::equalsIgnoreCase);
        var id = brokerMessageId == null || brokerMessageId.isBlank()
                ? UUID.randomUUID()
                : UUID.nameUUIDFromBytes(("prefab:" + namespace.length() + ":" + namespace + ":" + brokerMessageId)
                        .getBytes(StandardCharsets.UTF_8));
        copy.put(MESSAGE_ID, id.toString());
        return Map.copyOf(copy);
    }

    /**
     * Merges IDs without duplicates, keeping the newest IDs if the cap is exceeded.
     *
     * @param first IDs in their existing order
     * @param second IDs to append
     * @param max maximum number of IDs to retain
     * @return merged IDs, oldest first
     */
    public static List<String> union(List<String> first, List<String> second, int max) {
        var merged = Stream.concat(first.stream(), second.stream()).distinct().toList();
        return merged.size() <= max ? merged : merged.subList(merged.size() - max, merged.size());
    }
}
