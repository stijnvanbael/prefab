package be.appify.prefab.example.showcase.events;

import be.appify.prefab.core.messaging.TestTracing;
import be.appify.prefab.example.showcase.customer.CustomerClient;
import be.appify.prefab.example.showcase.ordering.OrderClient;
import be.appify.prefab.example.showcase.support.Shop;
import be.appify.prefab.test.IntegrationTest;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.observation.ObservationRegistry;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.sdk.trace.data.SpanData;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * With a tracing bridge, a trace that starts at a request continues through the generated service operation, the
 * published event and the generated consumer of whichever messaging platform the showcase variant runs on (Kafka,
 * Pub/Sub, SNS/SQS or the in-memory bus), also through the broker (TASK-508).
 */
@IntegrationTest
@Import(TraceContinuationIntegrationTest.Tracing.class)
class TraceContinuationIntegrationTest {
    private static final String SERVICE = "prefab.service.operation";
    private static final String PUBLISH = "prefab.event.publish";
    private static final String CONSUME = "prefab.event.consume";
    private static final String TOPIC = "showcase.customer-deactivated";

    @Autowired CustomerClient customers;
    @Autowired OrderClient orders;
    @Autowired Shop shop;
    @Autowired TestTracing tracing;
    @Autowired ObservationRegistry registry;

    @Test
    void traceOfARequestContinuesThroughThePublishedEventIntoTheGeneratedConsumer() throws Exception {
        var customer = shop.registerCustomer();
        orders.createOrder(customer, shop.stockedProduct(10).id(), 1, BigDecimal.TEN);
        var request = Observation.start("http.request", registry);

        try (var ignored = request.openScope()) {
            customers.deactivate(customer);
        } finally {
            request.stop();
        }

        var http = tracing.onlySpan("http.request");
        await().atMost(ofSeconds(30)).untilAsserted(() -> {
            var service = onlySpan(SERVICE, "operation", "deactivate", http);
            var published = onlySpan(PUBLISH, "topic", TOPIC, http);
            var consumed = onlySpan(CONSUME, "topic", TOPIC, http);
            assertThat(service.getTraceId()).isEqualTo(http.getTraceId());
            assertThat(published.getParentSpanId()).isEqualTo(service.getSpanId());
            assertThat(published.getKind()).isEqualTo(SpanKind.PRODUCER);
            assertThat(consumed.getParentSpanId()).isEqualTo(published.getSpanId());
            assertThat(consumed.getKind()).isEqualTo(SpanKind.CONSUMER);
        });
    }

    /** The span of the trace of the request with a tag; other tests of the same context leave spans of their own. */
    private SpanData onlySpan(String name, String tag, String value, SpanData request) {
        List<SpanData> spans = tracing.spans(name).stream()
                .filter(span -> value.equals(span.getAttributes().get(AttributeKey.stringKey(tag))))
                .filter(span -> span.getTraceId().equals(request.getTraceId()))
                .toList();
        assertThat(spans).as("%s spans of %s in the trace of the request", name, value).hasSize(1);
        return spans.getFirst();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Tracing {
        @Bean
        TestTracing testTracing() {
            return new TestTracing();
        }

        @Bean
        ObservationHandler<Observation.Context> tracingHandler(TestTracing tracing) {
            return tracing.handler();
        }
    }
}
