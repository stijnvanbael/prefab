package be.appify.prefab.core.sns;

import be.appify.prefab.core.api.GeneratedCodeSupport;

/** Handle for a running SQS subscription. */
@FunctionalInterface
@GeneratedCodeSupport
public interface SqsSubscription extends AutoCloseable {

    /** Stops polling the queue. Messages that are being handled are not acknowledged. */
    @Override
    void close();
}
