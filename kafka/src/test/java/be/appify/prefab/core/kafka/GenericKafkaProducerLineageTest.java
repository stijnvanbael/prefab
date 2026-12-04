package be.appify.prefab.core.kafka;

import be.appify.prefab.core.domain.MessageLineage;
import be.appify.prefab.core.domain.MessageLineageHeaders;
import be.appify.prefab.core.messaging.EventRegistry;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GenericKafkaProducerLineageTest {
    @Test
    @SuppressWarnings("unchecked")
    void publishesDistinctMessageIdsForEveryTargetAndCorrelatesToTheCause() {
        var template = (KafkaTemplate<String, Object>) mock(KafkaTemplate.class);
        var registry = mock(EventRegistry.class);
        var lineage = new MessageLineage(true);
        var producer = new GenericKafkaProducer(template, registry, lineage);
        var event = "event";
        when(registry.keyFor(event)).thenReturn(Optional.empty());
        when(template.send(any(ProducerRecord.class))).thenReturn(CompletableFuture.completedFuture(null));

        lineage.runWith(new MessageLineage.Context("cause", List.of()), () -> producer.dispatch(event, "one", "two"));

        var records = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(template, org.mockito.Mockito.times(2)).send(records.capture());
        var first = records.getAllValues().get(0);
        var second = records.getAllValues().get(1);
        assertThat(value(first, MessageLineageHeaders.CORRELATION_IDS)).isEqualTo("cause");
        assertThat(value(second, MessageLineageHeaders.CORRELATION_IDS)).isEqualTo("cause");
        assertThat(value(first, MessageLineageHeaders.MESSAGE_ID)).isNotBlank()
                .isNotEqualTo(value(second, MessageLineageHeaders.MESSAGE_ID));
    }

    @Test
    @SuppressWarnings("unchecked")
    void doesNotAddCorrelationWithoutACause() {
        var template = (KafkaTemplate<String, Object>) mock(KafkaTemplate.class);
        var registry = mock(EventRegistry.class);
        var producer = new GenericKafkaProducer(template, registry, new MessageLineage(true));
        when(registry.keyFor("event")).thenReturn(Optional.empty());
        when(template.send(any(ProducerRecord.class))).thenReturn(CompletableFuture.completedFuture(null));

        producer.dispatch("event", "topic");

        var record = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(template).send(record.capture());
        assertThat(value(record.getValue(), MessageLineageHeaders.MESSAGE_ID)).isNotBlank();
        assertThat(record.getValue().headers().lastHeader(MessageLineageHeaders.CORRELATION_IDS)).isNull();
    }

    private static String value(ProducerRecord<?, ?> record, String name) {
        return new String(record.headers().lastHeader(name).value(), StandardCharsets.UTF_8);
    }
}
