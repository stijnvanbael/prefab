package be.appify.prefab.test.inmemory.messaging;

import be.appify.prefab.core.domain.MessageLineage;
import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.messaging.MessageTracing;
import be.appify.prefab.core.versioning.EventMigrator;
import be.appify.prefab.kafka.DynamicDeserializer;
import be.appify.prefab.kafka.DynamicSerializer;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.observation.transport.SenderContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.transaction.support.TransactionOperations;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The bus is the broker of in-memory runs, so it has to carry what a tracing bridge writes into the carrier of the
 * publish observation, exactly as the Kafka, Pub/Sub and SNS publishers do. That a trace continues through the
 * consumer is verified in the in-memory showcase, with a real tracing bridge.
 */
class InMemoryEventBusTracingTest {
    private static final String TRACEPARENT = "traceparent";
    private static final String TRACE = "00-0123456789abcdef0123456789abcdef-0123456789abcdef-01";

    record UserCreated(String id) {
    }

    private EventRegistry registry;
    private KafkaMessageCodec codec;
    private final List<Map<String, String>> delivered = new ArrayList<>();

    @BeforeEach
    void setUp() {
        registry = new EventRegistry();
        registry.register("users", UserCreated.class, JsonFormat.class);
        var properties = new KafkaProperties();
        var formats = SerializationFormats.of(new JsonFormat());
        codec = new KafkaMessageCodec(new DynamicSerializer(properties, formats, registry),
                new DynamicDeserializer(properties, formats, registry, EventMigrator.none()), registry);
    }

    @Test
    void dispatchedMessagesCarryTheTraceContextOfTheBridge() {
        var bus = busWith(tracingBridge());
        bus.subscribe("users", "consumer", message -> delivered.add(message.headers()));

        bus.dispatch(new UserCreated("1"));

        assertThat(delivered).singleElement().satisfies(headers -> assertThat(headers).containsEntry(TRACEPARENT, TRACE));
    }

    @Test
    void messagesPublishedWithExplicitHeadersCarryTheTraceContextToo() {
        var bus = busWith(tracingBridge());
        bus.subscribe("users", "consumer", message -> delivered.add(message.headers()));

        bus.publish(new UserCreated("1"), "users", Map.of("custom", "value"));

        assertThat(delivered).singleElement().satisfies(headers -> assertThat(headers)
                .containsEntry(TRACEPARENT, TRACE).containsEntry("custom", "value"));
    }

    @Test
    void messagesCarryNoTraceContextWithoutATracingBridge() {
        var bus = busWith(MessageTracing.disabled());
        bus.subscribe("users", "consumer", message -> delivered.add(message.headers()));

        bus.dispatch(new UserCreated("1"));

        assertThat(delivered).singleElement().satisfies(headers -> assertThat(headers).doesNotContainKey(TRACEPARENT));
    }

    /** What a tracing bridge does for a sender observation: write the trace context into the carrier. */
    private static MessageTracing tracingBridge() {
        var registry = ObservationRegistry.create();
        registry.observationConfig().observationHandler(new ObservationHandler<Observation.Context>() {
            @Override
            @SuppressWarnings("unchecked")
            public void onStart(Observation.Context context) {
                var sender = (SenderContext<Map<String, String>>) context;
                sender.getSetter().set(sender.getCarrier(), TRACEPARENT, TRACE);
            }

            @Override
            public boolean supportsContext(Observation.Context context) {
                return context instanceof SenderContext;
            }
        });
        return new MessageTracing(registry);
    }

    private InMemoryEventBus busWith(MessageTracing messageTracing) {
        return new InMemoryEventBus(registry, List.of(codec), TransactionOperations.withoutTransaction(),
                new MessageLineage(false), messageTracing);
    }
}
