package be.appify.prefab.test.pubsub;

import be.appify.prefab.pubsub.PubSubUtil;
import com.google.cloud.spring.pubsub.PubSubAdmin;
import com.google.pubsub.v1.ProjectSubscriptionName;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Component;

/**
 * Removes Pub/Sub infrastructure for test isolation.
 * <p>
 * These operations delete topics and subscriptions in bulk. They live in {@code prefab-test} rather than on the
 * production {@link PubSubUtil}, so that no application bean can wipe real infrastructure by mistake.
 */
@Component
@ConditionalOnBean(PubSubUtil.class)
public class PubSubTestCleaner {
    private static final Logger log = LoggerFactory.getLogger(PubSubTestCleaner.class);
    private final String projectId;
    private final PubSubUtil pubSubUtil;
    private final PubSubAdmin pubSubAdmin;

    /**
     * Constructs a new PubSubTestCleaner.
     *
     * @param projectId   the GCP project in which {@link PubSubUtil} provisions subscriptions; the admin client
     *                    may default to another project, so subscription names are qualified with this one
     * @param pubSubUtil  the Pub/Sub utility whose subscriptions are managed
     * @param pubSubAdmin the Pub/Sub admin client used to delete topics and subscriptions
     */
    public PubSubTestCleaner(
            @Value("${spring.cloud.gcp.project-id}") String projectId,
            PubSubUtil pubSubUtil,
            PubSubAdmin pubSubAdmin
    ) {
        this.projectId = projectId;
        this.pubSubUtil = pubSubUtil;
        this.pubSubAdmin = pubSubAdmin;
    }

    /**
     * Gives every subscription a clean slate: stops delivery, waits for in-flight messages to settle, discards any
     * unprocessed backlog and recreates each subscription empty and re-subscribed.
     * <p>
     * Production processing semantics are unchanged; this only drops messages that were never delivered yet, so
     * events published by earlier tests cannot leak into later ones once their targets have been removed.
     */
    public void resetSubscriptions() {
        for (var request : pubSubUtil.suspendSubscriptions()) {
            try {
                deleteSubscription(pubSubUtil.subscriptionName(request));
                pubSubUtil.subscribeWithHandle(request);
            } catch (Exception e) {
                log.warn("Could not reset Pub/Sub subscription [{}]: {}", request.subscription(), e.getMessage(), e);
            }
        }
    }

    /** Deletes all Pub/Sub subscriptions in the project. */
    public void deleteAllSubscriptions() {
        pubSubAdmin.listSubscriptions().forEach(subscription -> pubSubAdmin.deleteSubscription(subscription.getName()));
    }

    /** Deletes all Pub/Sub topics in the project. */
    public void deleteAllTopics() {
        pubSubAdmin.listTopics().forEach(topic -> pubSubAdmin.deleteTopic(topic.getName()));
    }

    private void deleteSubscription(String subscription) {
        var subscriptionName = ProjectSubscriptionName.of(projectId, subscription).toString();
        if (pubSubAdmin.getSubscription(subscriptionName) != null) {
            pubSubAdmin.deleteSubscription(subscriptionName);
        }
    }
}
