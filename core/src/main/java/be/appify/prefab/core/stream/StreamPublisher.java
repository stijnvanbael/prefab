package be.appify.prefab.core.stream;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Publishes the messages of {@code @Streaming} push streams to whoever is subscribed, per aggregate id.
 *
 * <p>Prefab generates one subclass per aggregate with a push stream, for example {@code ChatSessionStreamPublisher}.
 * The generated service publishes to it and every frontend subscribes to it: the REST frontend streams the messages
 * as server-sent events, another frontend (a GraphQL subscription, for instance) can subscribe the same way.
 * Subscriptions live in memory and only receive messages published after they were made.
 */
public abstract class StreamPublisher {
    private static final Logger log = LoggerFactory.getLogger(StreamPublisher.class);

    private final Map<String, List<StreamSubscriber>> subscribers = new ConcurrentHashMap<>();

    /** Creates a publisher without subscribers. */
    protected StreamPublisher() {
    }

    /**
     * Subscribes to the messages published for the given aggregate.
     *
     * @param id         the id of the aggregate
     * @param subscriber receives the messages
     * @return the handle to cancel the subscription with
     */
    public StreamSubscription subscribe(String id, StreamSubscriber subscriber) {
        subscribers.computeIfAbsent(id, key -> new CopyOnWriteArrayList<>()).add(subscriber);
        return () -> unsubscribe(id, subscriber);
    }

    /**
     * Delivers a message to every subscriber of the given aggregate. A terminal message ends all of its
     * subscriptions. A subscriber that throws is cancelled and does not affect the others or the publisher.
     *
     * @param id      the id of the aggregate
     * @param message the message to deliver
     */
    public void publish(String id, StreamMessage message) {
        var current = subscribers.get(id);
        if (current == null) {
            return;
        }
        current.forEach(subscriber -> deliver(id, subscriber, message));
        if (message.terminal()) {
            subscribers.remove(id);
        }
    }

    private void deliver(String id, StreamSubscriber subscriber, StreamMessage message) {
        try {
            subscriber.onMessage(message);
        } catch (RuntimeException e) {
            log.warn("Cancelling a subscriber of stream {} after a failed delivery", id, e);
            unsubscribe(id, subscriber);
        }
    }

    private void unsubscribe(String id, StreamSubscriber subscriber) {
        subscribers.computeIfPresent(id, (key, current) -> {
            current.remove(subscriber);
            return current.isEmpty() ? null : current;
        });
    }
}
