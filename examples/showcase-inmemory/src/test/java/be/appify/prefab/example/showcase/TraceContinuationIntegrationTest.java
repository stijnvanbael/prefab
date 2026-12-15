package be.appify.prefab.example.showcase;

import be.appify.prefab.core.messaging.MessageTracing;
import be.appify.prefab.core.messaging.TestTracing;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * With a tracing bridge, a trace that starts at a request continues through the generated service operation, the
 * published event and the generated consumer on the in-memory Kafka bus (TASK-508).
 */
@IntegrationTest
@Import(TraceContinuationIntegrationTest.Tracing.class)
@TestPropertySource(properties = "prefab.test.containers=false")
class TraceContinuationIntegrationTest {
    private static final String SERVICE = "prefab.service.operation";
    private static final String CONSUME = "prefab.event.consume";
    private static final String TOPIC = "showcase.customer-deactivated";

    @Autowired MockMvc mvc;
    @Autowired Shop shop;
    @Autowired OrderClient orders;
    @Autowired TestTracing tracing;
    @Autowired ObservationRegistry registry;

    @Test
    void traceOfARequestContinuesThroughThePublishedEventIntoTheGeneratedConsumer() throws Exception {
        var customer = shop.registerCustomer();
        orders.createOrder(customer, shop.stockedProduct(10).id(), 1, BigDecimal.TEN);
        var request = Observation.start("http.request", registry);

        try (var ignored = request.openScope()) {
            mvc.perform(post("/customers/{id}/deactivation", customer).with(user("customer")).with(csrf()))
                    .andExpect(status().isOk());
        } finally {
            request.stop();
        }

        var http = tracing.onlySpan("http.request");
        var service = spans(SERVICE).stream()
                .filter(span -> "deactivate".equals(attribute(span, "operation")))
                .findFirst().orElseThrow();
        var published = spans(MessageTracing.PUBLISH_OBSERVATION).stream()
                .filter(span -> TOPIC.equals(attribute(span, "topic")))
                .findFirst().orElseThrow();
        var consumed = spans(CONSUME).stream()
                .filter(span -> TOPIC.equals(attribute(span, "topic")))
                .findFirst().orElseThrow();
        assertThat(service.getTraceId()).isEqualTo(http.getTraceId());
        assertThat(published.getTraceId()).isEqualTo(http.getTraceId());
        assertThat(published.getParentSpanId()).isEqualTo(service.getSpanId());
        assertThat(published.getKind()).isEqualTo(SpanKind.PRODUCER);
        assertThat(consumed.getTraceId()).isEqualTo(http.getTraceId());
        assertThat(consumed.getParentSpanId()).isEqualTo(published.getSpanId());
        assertThat(consumed.getKind()).isEqualTo(SpanKind.CONSUMER);
    }

    private List<SpanData> spans(String name) {
        return tracing.spans(name);
    }

    private static String attribute(SpanData span, String key) {
        return span.getAttributes().get(AttributeKey.stringKey(key));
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
