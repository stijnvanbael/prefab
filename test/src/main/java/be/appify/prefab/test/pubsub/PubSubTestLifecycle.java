package be.appify.prefab.test.pubsub;

import be.appify.prefab.core.pubsub.PubSubUtil;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Component;

import javax.annotation.PreDestroy;

/**
 * Lifecycle management for Pub/Sub tests.
 */
@Component
@ConditionalOnBean(PubSubUtil.class)
public class PubSubTestLifecycle {
    private final PubSubTestCleaner cleaner;

    /**
     * Constructs a new PubSubTestLifecycle.
     *
     * @param cleaner the Pub/Sub test cleaner
     */
    public PubSubTestLifecycle(PubSubTestCleaner cleaner) {
        this.cleaner = cleaner;
    }

    /**
     * Cleans up all Pub/Sub topics and subscriptions when the context is destroyed.
     */
    @PreDestroy
    public void cleanUp() {
        cleaner.deleteAllSubscriptions();
        cleaner.deleteAllTopics();
    }
}
