package be.appify.prefab.core.kafka;

import be.appify.prefab.core.api.GeneratedCodeSupport;
import be.appify.prefab.core.domain.MessageLineage;
import be.appify.prefab.core.domain.MessageLineageHeaders;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.support.KafkaHeaders;

/** Stable lineage for Kafka records that do not have a message ID. */
@GeneratedCodeSupport
public final class KafkaMessageLineage {
    private KafkaMessageLineage() {
    }

    /**
     * Adds an internal ID derived from the record coordinates if no usable ID was supplied.
     * The input headers are not modified; missing coordinates leave the headers unchanged.
     *
     * @param headers Spring Kafka listener headers
     * @return the headers with a stable fallback ID
     */
    public static Map<String, ?> withFallbackId(Map<String, ?> headers) {
        if (hasMessageId(headers)) {
            return headers;
        }
        var topic = headers.get(KafkaHeaders.RECEIVED_TOPIC);
        var partition = headers.get(KafkaHeaders.RECEIVED_PARTITION);
        var offset = headers.get(KafkaHeaders.OFFSET);
        if (!(topic instanceof String name) || !(partition instanceof Number part) || !(offset instanceof Number position)) {
            return headers;
        }
        var copy = new HashMap<String, Object>(headers);
        copy.keySet().removeIf(MessageLineageHeaders.MESSAGE_ID::equalsIgnoreCase);
        copy.put(MessageLineageHeaders.MESSAGE_ID, fallbackId(name, part.intValue(), position.longValue()));
        return copy;
    }

    /**
     * Adds a fallback ID to a dead-letter record when lineage is enabled and the source lacks one.
     *
     * @param recoverer dead-letter publisher to configure
     * @param lineage lineage configuration
     */
    public static void configureDeadLetterHeaders(DeadLetterPublishingRecoverer recoverer, MessageLineage lineage) {
        recoverer.addHeadersFunction((record, exception) -> {
            var headers = new RecordHeaders();
            if (lineage.enabled() && !hasMessageId(record)) {
                headers.add(MessageLineageHeaders.MESSAGE_ID,
                        fallbackId(record.topic(), record.partition(), record.offset()).getBytes(StandardCharsets.UTF_8));
            }
            return headers;
        });
    }

    private static boolean hasMessageId(ConsumerRecord<?, ?> record) {
        for (var header : record.headers()) {
            if (MessageLineageHeaders.MESSAGE_ID.equalsIgnoreCase(header.key()) && header.value() != null
                    && !new String(header.value(), StandardCharsets.UTF_8).isBlank()) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasMessageId(Map<String, ?> headers) {
        return headers.entrySet().stream()
                .filter(entry -> MessageLineageHeaders.MESSAGE_ID.equalsIgnoreCase(entry.getKey()))
                .map(Map.Entry::getValue)
                .anyMatch(value -> value != null && !(value instanceof byte[] bytes
                        ? new String(bytes, StandardCharsets.UTF_8) : value.toString()).isBlank());
    }

    private static String fallbackId(String topic, int partition, long offset) {
        var coordinates = "prefab:kafka:" + topic.length() + ":" + topic + ":" + partition + ":" + offset;
        return UUID.nameUUIDFromBytes(coordinates.getBytes(StandardCharsets.UTF_8)).toString();
    }
}
