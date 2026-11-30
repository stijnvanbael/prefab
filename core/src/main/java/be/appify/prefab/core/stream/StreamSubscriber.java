package be.appify.prefab.core.stream;

/** Receives the messages published to a stream. */
@FunctionalInterface
public interface StreamSubscriber {

    /**
     * Called for every message published to the stream this subscriber is subscribed to. An exception cancels
     * the subscription of this subscriber only.
     *
     * @param message the published message
     */
    void onMessage(StreamMessage message);
}
