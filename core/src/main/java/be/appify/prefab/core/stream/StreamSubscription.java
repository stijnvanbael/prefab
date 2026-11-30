package be.appify.prefab.core.stream;

/** The handle of a subscription to a stream. */
@FunctionalInterface
public interface StreamSubscription {

    /** Stops the delivery of messages to the subscriber. Cancelling more than once has no effect. */
    void cancel();
}
