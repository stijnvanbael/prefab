package be.appify.prefab.core.stream;

import java.io.IOException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Connects the REST frontend's server-sent events to a {@link StreamPublisher}. */
public final class SseStreams {

    private SseStreams() {
        // Utility class
    }

    /**
     * Subscribes a new emitter to the messages published for the given aggregate. The emitter has no timeout and
     * unsubscribes when it completes, times out or fails. A terminal message completes it.
     *
     * @param publisher the publisher of the aggregate
     * @param id        the id of the aggregate
     * @return the emitter to return from the controller
     */
    public static SseEmitter subscribe(StreamPublisher publisher, String id) {
        var emitter = new SseEmitter(0L);
        var subscription = publisher.subscribe(id, message -> send(emitter, message));
        emitter.onCompletion(subscription::cancel);
        emitter.onTimeout(subscription::cancel);
        emitter.onError(error -> subscription.cancel());
        return emitter;
    }

    private static void send(SseEmitter emitter, StreamMessage message) {
        try {
            emitter.send(SseEmitter.event().name(message.event()).data(message.data()));
            if (message.terminal()) {
                emitter.complete();
            }
        } catch (IOException e) {
            emitter.completeWithError(e);
        }
    }
}
