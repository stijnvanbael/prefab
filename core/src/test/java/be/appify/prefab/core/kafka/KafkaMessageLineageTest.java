package be.appify.prefab.core.kafka;

import be.appify.prefab.core.domain.MessageLineageHeaders;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.support.KafkaHeaders;

import static org.assertj.core.api.Assertions.assertThat;

class KafkaMessageLineageTest {
    @Test
    void retriesAndReplayUseTheSameIdWithoutMutatingSourceHeaders() {
        var headers = Map.<String, Object>of(KafkaHeaders.RECEIVED_TOPIC, "orders",
                KafkaHeaders.RECEIVED_PARTITION, 2, KafkaHeaders.OFFSET, 42L);

        var first = KafkaMessageLineage.withFallbackId(headers);
        var retry = KafkaMessageLineage.withFallbackId(headers);
        var other = KafkaMessageLineage.withFallbackId(Map.of(KafkaHeaders.RECEIVED_TOPIC, "orders",
                KafkaHeaders.RECEIVED_PARTITION, 2, KafkaHeaders.OFFSET, 43L));

        assertThat(first.get(MessageLineageHeaders.MESSAGE_ID)).isEqualTo(retry.get(MessageLineageHeaders.MESSAGE_ID));
        assertThat(first.get(MessageLineageHeaders.MESSAGE_ID)).isNotEqualTo(other.get(MessageLineageHeaders.MESSAGE_ID));
        assertThat(headers).doesNotContainKey(MessageLineageHeaders.MESSAGE_ID);
    }

    @Test
    void suppliedMessageIdIsPreserved() {
        var headers = Map.<String, Object>of(MessageLineageHeaders.MESSAGE_ID,
                "caller-id".getBytes(StandardCharsets.UTF_8), KafkaHeaders.RECEIVED_TOPIC, "orders",
                KafkaHeaders.RECEIVED_PARTITION, 2, KafkaHeaders.OFFSET, 42L);

        assertThat(KafkaMessageLineage.withFallbackId(headers)).isSameAs(headers);
    }
}
