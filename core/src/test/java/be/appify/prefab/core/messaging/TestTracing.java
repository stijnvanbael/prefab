package be.appify.prefab.core.messaging;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.observation.ObservationHandler.FirstMatchingCompositeObservationHandler;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.tracing.handler.DefaultTracingObservationHandler;
import io.micrometer.tracing.handler.PropagatingReceiverTracingObservationHandler;
import io.micrometer.tracing.handler.PropagatingSenderTracingObservationHandler;
import io.micrometer.tracing.otel.bridge.OtelCurrentTraceContext;
import io.micrometer.tracing.otel.bridge.OtelPropagator;
import io.micrometer.tracing.otel.bridge.OtelTracer;
import io.opentelemetry.api.trace.propagation.W3CTraceContextPropagator;
import io.opentelemetry.context.propagation.ContextPropagators;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor;
import java.util.List;
import java.util.Map;

/**
 * An observation registry wired to Micrometer's real tracing handlers, the OpenTelemetry bridge and the W3C
 * {@code traceparent} propagator, recording finished spans in memory, so that tests can follow a trace across a message
 * the way an application with {@code micrometer-tracing-bridge-otel} does.
 *
 * <p>Shared with the tests of the messaging platform modules through the test-jar of {@code prefab-core}.</p>
 */
public final class TestTracing {
    /** Name of the header the W3C propagator writes. */
    public static final String TRACE_HEADER = "traceparent";

    /** Name of the observation the generated consumers create. */
    public static final String CONSUME_OBSERVATION = "prefab.event.consume";

    private final InMemorySpanExporter exporter = InMemorySpanExporter.create();
    private final ObservationRegistry registry = ObservationRegistry.create();
    private final ObservationHandler<Observation.Context> handler;

    /** Creates a registry with the sender, receiver and default tracing handlers. */
    public TestTracing() {
        var openTelemetry = OpenTelemetrySdk.builder()
                .setTracerProvider(SdkTracerProvider.builder()
                        .addSpanProcessor(SimpleSpanProcessor.create(exporter))
                        .build())
                .setPropagators(ContextPropagators.create(W3CTraceContextPropagator.getInstance()))
                .build();
        var otelTracer = openTelemetry.getTracer("prefab-test");
        var tracer = new OtelTracer(otelTracer, new OtelCurrentTraceContext(), event -> { });
        var propagator = new OtelPropagator(openTelemetry.getPropagators(), otelTracer);
        handler = new FirstMatchingCompositeObservationHandler(
                new PropagatingReceiverTracingObservationHandler<>(tracer, propagator),
                new PropagatingSenderTracingObservationHandler<>(tracer, propagator),
                new DefaultTracingObservationHandler(tracer));
        registry.observationConfig().observationHandler(handler);
    }

    /**
     * Returns the tracing handlers, to register as a bean in an application that has its own registry.
     *
     * @return the handler that creates the spans and propagates their context
     */
    public ObservationHandler<Observation.Context> handler() {
        return handler;
    }

    /**
     * Returns the registry to publish and consume with.
     *
     * @return the observation registry
     */
    public ObservationRegistry registry() {
        return registry;
    }

    /**
     * Returns the publisher support that records into this tracer.
     *
     * @return the message tracing
     */
    public MessageTracing messageTracing() {
        return new MessageTracing(registry);
    }

    /**
     * Handles a message the way a generated consumer does: with the headers of the message bound and a
     * {@code prefab.event.consume} observation around the handler.
     *
     * @param headers the transport headers, attributes or message attributes of the message
     */
    public void consume(Map<String, ?> headers) {
        IncomingMessage.runWith(headers, () -> {
            var observation = Observation.createNotStarted(CONSUME_OBSERVATION, IncomingMessage::receiverContext, registry)
                    .start();
            try (var ignored = observation.openScope()) {
                // The generated handler runs here.
            }
            observation.stop();
        });
    }

    /**
     * Returns the finished spans with a name.
     *
     * @param name the span name
     * @return the spans with that name, oldest first
     */
    public List<SpanData> spans(String name) {
        return exporter.getFinishedSpanItems().stream().filter(span -> name.equals(span.getName())).toList();
    }

    /**
     * Returns the only finished span with a name.
     *
     * @param name the span name
     * @return the span
     */
    public SpanData onlySpan(String name) {
        var spans = spans(name);
        if (spans.size() != 1) {
            throw new AssertionError("Expected one span named " + name + " but found " + spans.size()
                    + " among " + exporter.getFinishedSpanItems().stream().map(SpanData::getName).toList());
        }
        return spans.getFirst();
    }
}
