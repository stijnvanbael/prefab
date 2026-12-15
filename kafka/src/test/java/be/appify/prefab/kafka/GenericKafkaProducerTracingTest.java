package be.appify.prefab.kafka;

import be.appify.prefab.core.domain.MessageLineage;
import be.appify.prefab.core.domain.MessageLineageHeaders;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.messaging.MessageTracing;
import be.appify.prefab.core.messaging.TestTracing;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GenericKafkaProducerTracingTest {
    private static final String CONSUME = TestTracing.CONSUME_OBSERVATION;

    private final TestTracing tracing = new TestTracing();
    private KafkaTemplate<String, Object> template;
    private EventRegistry registry;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        template = (KafkaTemplate<String, Object>) mock(KafkaTemplate.class);
        registry = mock(EventRegistry.class);
        when(registry.keyFor("event")).thenReturn(Optional.empty());
        when(template.send(any(ProducerRecord.class))).thenReturn(CompletableFuture.completedFuture(null));
    }

    @Test
    void consumerSpanSharesTheTraceOfTheProducerSpan() {
        var producer = new GenericKafkaProducer(template, registry, new MessageLineage(false), tracing.messageTracing());

        producer.dispatch("event", "orders");
        tracing.consume(headersOf(sentRecord()));

        var published = tracing.onlySpan(MessageTracing.PUBLISH_OBSERVATION);
        var consumed = tracing.onlySpan(CONSUME);
        assertThat(consumed.getTraceId()).isEqualTo(published.getTraceId());
        assertThat(consumed.getParentSpanId()).isEqualTo(published.getSpanId());
    }

    @Test
    void traceContextTravelsNextToTheLineageHeaders() {
        var producer = new GenericKafkaProducer(template, registry, new MessageLineage(true), tracing.messageTracing());

        producer.dispatch("event", "orders");

        assertThat(headersOf(sentRecord())).containsKeys(
                TestTracing.TRACE_HEADER, MessageLineageHeaders.MESSAGE_ID);
    }

    @Test
    void messageWithoutTraceContextIsConsumedInANewTrace() {
        var producer = new GenericKafkaProducer(template, registry, new MessageLineage(false));
        when(template.send("orders", null, "event")).thenReturn(CompletableFuture.completedFuture(null));

        producer.dispatch("event", "orders");
        tracing.consume(Map.of());

        verify(template).send("orders", null, "event");
        assertThat(tracing.onlySpan(CONSUME).getParentSpanContext().isValid()).isFalse();
    }

    private ProducerRecord<?, ?> sentRecord() {
        var record = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(template).send(record.capture());
        return record.getValue();
    }

    /** The headers as Spring Kafka hands them to a listener: names to bytes. */
    private static Map<String, Object> headersOf(ProducerRecord<?, ?> record) {
        var headers = new HashMap<String, Object>();
        record.headers().forEach(header -> headers.put(header.key(), header.value()));
        assertThat(headers.values()).allMatch(value -> value instanceof byte[]);
        assertThat(new String((byte[]) headers.get(TestTracing.TRACE_HEADER), StandardCharsets.UTF_8))
                .startsWith("00-");
        return headers;
    }
}
