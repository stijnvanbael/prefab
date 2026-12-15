package be.appify.prefab.core.messaging;

import be.appify.prefab.core.domain.MessageLineage;
import io.micrometer.observation.Observation;
import io.opentelemetry.api.trace.SpanKind;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IncomingMessageTest {
    private static final String CONSUME = TestTracing.CONSUME_OBSERVATION;
    private static final String TRACE_ID = "0123456789abcdef0123456789abcdef";
    private static final String SPAN_ID = "fedcba9876543210";
    private static final String TRACEPARENT = "00-" + TRACE_ID + "-" + SPAN_ID + "-01";
    private static final String OTHER_TRACEPARENT = "00-aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa-bbbbbbbbbbbbbbbb-01";

    private final TestTracing tracing = new TestTracing();

    @Test
    void consumerSpanContinuesTheTraceOfTheProducerSpan() {
        var published = new AtomicReference<Map<String, String>>();
        tracing.messageTracing().publish(new MessageTracing.Destination("kafka", "orders", "shop.OrderPlaced"),
                published::set);

        consume(published.get());

        var producer = tracing.onlySpan(MessageTracing.PUBLISH_OBSERVATION);
        var consumer = tracing.onlySpan(CONSUME);
        assertThat(consumer.getTraceId()).isEqualTo(producer.getTraceId());
        assertThat(consumer.getParentSpanId()).isEqualTo(producer.getSpanId());
        assertThat(consumer.getKind()).isEqualTo(SpanKind.CONSUMER);
    }

    @Test
    void messageWithoutTraceContextStartsANewTrace() {
        consume(Map.of("unrelated", "value"));

        var consumer = tracing.onlySpan(CONSUME);
        assertThat(consumer.getParentSpanContext().isValid()).isFalse();
    }

    @Test
    void handlerWithoutAMessageStartsANewTrace() {
        newConsumeObservation().start().stop();

        assertThat(tracing.onlySpan(CONSUME).getParentSpanContext().isValid()).isFalse();
    }

    @Test
    void headersAreReadCaseInsensitivelyAndAsBytes() {
        consume(Map.of("TraceParent", TRACEPARENT.getBytes(StandardCharsets.UTF_8)));

        var consumer = tracing.onlySpan(CONSUME);
        assertThat(consumer.getTraceId()).isEqualTo(TRACE_ID);
        assertThat(consumer.getParentSpanId()).isEqualTo(SPAN_ID);
    }

    @Test
    void headersAreBoundThroughMessageLineageEvenWhenLineageIsDisabled() {
        var lineage = new MessageLineage(false);

        lineage.runWithIncoming(Map.of(TestTracing.TRACE_HEADER, TRACEPARENT), () ->
                newConsumeObservation().start().stop());

        assertThat(tracing.onlySpan(CONSUME).getTraceId()).isEqualTo(TRACE_ID);
    }

    @Test
    void headersOfAnOuterMessageAreRestoredAfterANestedOne() {
        IncomingMessage.runWith(Map.of(TestTracing.TRACE_HEADER, TRACEPARENT), () -> {
            IncomingMessage.runWith(Map.of(TestTracing.TRACE_HEADER, OTHER_TRACEPARENT), () -> { });
            newConsumeObservation().start().stop();
        });
        newConsumeObservation().start().stop();

        assertThat(tracing.spans(CONSUME)).first().satisfies(span -> assertThat(span.getTraceId()).isEqualTo(TRACE_ID));
        assertThat(tracing.spans(CONSUME)).last().satisfies(span ->
                assertThat(span.getParentSpanContext().isValid()).isFalse());
    }

    private void consume(Map<String, ?> headers) {
        tracing.consume(headers);
    }

    private Observation newConsumeObservation() {
        return Observation.createNotStarted(CONSUME, IncomingMessage::receiverContext, tracing.registry());
    }
}
