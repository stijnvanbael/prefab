package be.appify.prefab.core.messaging;

import be.appify.prefab.core.domain.TypedEvent;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.observation.transport.Kind;
import io.micrometer.observation.transport.SenderContext;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Continues a trace across a message broker on the publishing side.
 *
 * <p>A publisher runs its encoding and sending inside {@link #publish(Destination, Consumer)}. That starts a
 * {@code prefab.event.publish} observation around it, with a {@link SenderContext} whose carrier is a map. The
 * application's tracing bridge (when it has one) writes the trace context of the new span into the carrier, using the
 * propagator it is configured with (W3C {@code traceparent}, B3, ...), and the publisher adds those entries to the
 * headers, attributes or message attributes of the message. {@link IncomingMessage} reads them on the consuming side.
 *
 * <p>Without a tracing bridge the carrier stays empty, so the message is the same as it was before tracing existed and
 * the observation costs next to nothing.
 */
public final class MessageTracing {
    /** Name of the observation around publishing an event. */
    public static final String PUBLISH_OBSERVATION = "prefab.event.publish";

    private final ObservationRegistry registry;

    /**
     * Creates the tracing support.
     *
     * @param registry the registry the publish observations are recorded in
     */
    public MessageTracing(ObservationRegistry registry) {
        this.registry = registry;
    }

    /**
     * Creates support that records nothing, for publishers constructed directly.
     *
     * @return tracing support without an observation registry
     */
    public static MessageTracing disabled() {
        return new MessageTracing(ObservationRegistry.NOOP);
    }

    /**
     * Runs a publication inside a publish observation.
     *
     * @param destination
     *         where the event is published to; its tags describe the observation
     * @param publisher
     *         encodes and sends the message, given the trace headers to add to it; empty when nothing propagates
     *         trace context
     */
    public void publish(Destination destination, Consumer<Map<String, String>> publisher) {
        var carrier = new HashMap<String, String>();
        var context = new SenderContext<Map<String, String>>(Map::put, Kind.PRODUCER);
        context.setCarrier(carrier);
        var observation = Observation.createNotStarted(PUBLISH_OBSERVATION, () -> context, registry)
                .lowCardinalityKeyValue("platform", destination.platform())
                .lowCardinalityKeyValue("topic", destination.topic())
                .lowCardinalityKeyValue("event.type", destination.eventType())
                .lowCardinalityKeyValue("outcome", "success")
                .start();
        var scope = observation.openScope();
        try {
            publisher.accept(Map.copyOf(carrier));
        } catch (RuntimeException | Error error) {
            observation.error(error);
            observation.lowCardinalityKeyValue("outcome", "error");
            throw error;
        } finally {
            scope.close();
            observation.stop();
        }
    }

    /**
     * Where an event is published to.
     *
     * @param platform
     *         the messaging platform, such as {@code kafka}
     * @param topic
     *         the topic the event is published on
     * @param eventType
     *         the class name of the event
     */
    public record Destination(String platform, String topic, String eventType) {

        /**
         * Describes the publication of an event.
         *
         * @param platform
         *         the messaging platform, such as {@code kafka}
         * @param topic
         *         the topic the event is published on
         * @param event
         *         the event, possibly wrapped in a {@link TypedEvent}
         * @return the destination
         */
        public static Destination of(String platform, String topic, Object event) {
            return new Destination(platform, topic, TypedEvent.payload(event).getClass().getName());
        }
    }
}
