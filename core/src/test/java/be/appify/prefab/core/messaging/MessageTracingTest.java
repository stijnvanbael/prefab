package be.appify.prefab.core.messaging;

import io.micrometer.observation.Observation;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.micrometer.observation.ObservationRegistry;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MessageTracingTest {
    private static final MessageTracing.Destination DESTINATION =
            new MessageTracing.Destination("kafka", "orders", "shop.OrderPlaced");

    private final TestTracing tracing = new TestTracing();

    @Test
    void publisherReceivesTheTraceContextOfTheProducerSpan() {
        var received = new AtomicReference<Map<String, String>>();

        tracing.messageTracing().publish(DESTINATION, received::set);

        var producer = tracing.onlySpan(MessageTracing.PUBLISH_OBSERVATION);
        assertThat(received.get().get(TestTracing.TRACE_HEADER))
                .startsWith("00-" + producer.getTraceId() + "-" + producer.getSpanId() + "-");
        assertThat(producer.getKind()).isEqualTo(SpanKind.PRODUCER);
        assertThat(producer.getAttributes().asMap()).containsEntry(AttributeKey.stringKey("platform"), "kafka")
                .containsEntry(AttributeKey.stringKey("topic"), "orders")
                .containsEntry(AttributeKey.stringKey("event.type"), "shop.OrderPlaced")
                .containsEntry(AttributeKey.stringKey("outcome"), "success");
    }

    @Test
    void producerSpanIsAChildOfTheCurrentObservation() {
        var request = Observation.start("http.request", tracing.registry());
        try (var ignored = request.openScope()) {
            tracing.messageTracing().publish(DESTINATION, headers -> { });
        }
        request.stop();

        var producer = tracing.onlySpan(MessageTracing.PUBLISH_OBSERVATION);
        var parent = tracing.onlySpan("http.request");
        assertThat(producer.getTraceId()).isEqualTo(parent.getTraceId());
        assertThat(producer.getParentSpanId()).isEqualTo(parent.getSpanId());
    }

    @Test
    void publisherReceivesNoHeadersWithoutATracingHandler() {
        var received = new AtomicReference<Map<String, String>>();

        new MessageTracing(ObservationRegistry.create()).publish(DESTINATION, received::set);
        MessageTracing.disabled().publish(DESTINATION, received::set);

        assertThat(received.get()).isEmpty();
    }

    @Test
    void failureOfThePublicationIsRecordedAndRethrown() {
        var failure = new IllegalStateException("broker down");

        assertThatThrownBy(() -> tracing.messageTracing().publish(DESTINATION, headers -> {
            throw failure;
        })).isSameAs(failure);

        var producer = tracing.onlySpan(MessageTracing.PUBLISH_OBSERVATION);
        assertThat(producer.getAttributes().get(AttributeKey.stringKey("outcome"))).isEqualTo("error");
        assertThat(producer.getStatus().getStatusCode()).isEqualTo(StatusCode.ERROR);
    }
}
