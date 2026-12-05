package be.appify.prefab.test.pubsub;

import be.appify.prefab.pubsub.PubSubUtil;
import be.appify.prefab.pubsub.SubscriptionRequest;
import com.google.pubsub.v1.ProjectSubscriptionName;
import com.google.cloud.spring.pubsub.PubSubAdmin;
import com.google.pubsub.v1.PubsubMessage;
import com.google.pubsub.v1.Subscription;
import com.google.pubsub.v1.Topic;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PubSubTestCleanerTest {
    private static final String PROJECT = "provisioning-project";
    private final PubSubUtil pubSubUtil = mock(PubSubUtil.class);
    private final PubSubAdmin pubSubAdmin = mock(PubSubAdmin.class);
    private final PubSubTestCleaner cleaner = new PubSubTestCleaner(PROJECT, pubSubUtil, pubSubAdmin);

    @Test
    void resetDeletesAndResubscribesEverySuspendedSubscription() {
        var first = request("topic", "first");
        var second = request("other-topic", "second");
        when(pubSubUtil.suspendSubscriptions()).thenReturn(List.of(first, second));
        when(pubSubAdmin.getSubscription(any(String.class))).thenReturn(Subscription.getDefaultInstance());

        cleaner.resetSubscriptions();

        InOrder order = inOrder(pubSubUtil, pubSubAdmin);
        order.verify(pubSubUtil).suspendSubscriptions();
        order.verify(pubSubAdmin).deleteSubscription(qualified("first"));
        order.verify(pubSubUtil).subscribeWithHandle(first);
        order.verify(pubSubAdmin).deleteSubscription(qualified("second"));
        order.verify(pubSubUtil).subscribeWithHandle(second);
    }

    @Test
    void resetSkipsDeletingASubscriptionThatDoesNotExist() {
        var request = request("topic", "first");
        when(pubSubUtil.suspendSubscriptions()).thenReturn(List.of(request));
        when(pubSubAdmin.getSubscription(qualified("first"))).thenReturn(null);

        cleaner.resetSubscriptions();

        verify(pubSubAdmin, never()).deleteSubscription(any(String.class));
        verify(pubSubUtil).subscribeWithHandle(request);
    }

    @Test
    void resetContinuesWithTheNextSubscriptionWhenOneFails() {
        var first = request("topic", "first");
        var second = request("other-topic", "second");
        when(pubSubUtil.suspendSubscriptions()).thenReturn(List.of(first, second));
        when(pubSubAdmin.getSubscription(qualified("first"))).thenThrow(new IllegalStateException("unavailable"));
        when(pubSubAdmin.getSubscription(qualified("second"))).thenReturn(Subscription.getDefaultInstance());

        cleaner.resetSubscriptions();

        verify(pubSubUtil, never()).subscribeWithHandle(first);
        verify(pubSubUtil).subscribeWithHandle(second);
    }

    @Test
    void resetQualifiesSubscriptionsWithTheProvisioningProjectNotTheAdminDefault() {
        var request = request("topic", "first");
        when(pubSubUtil.suspendSubscriptions()).thenReturn(List.of(request));
        when(pubSubAdmin.getSubscription(qualified("first"))).thenReturn(Subscription.getDefaultInstance());

        cleaner.resetSubscriptions();

        // A short name would resolve in the admin's own project, which may differ from the provisioning one.
        verify(pubSubAdmin, never()).getSubscription("first");
        verify(pubSubAdmin, never()).deleteSubscription("first");
        verify(pubSubAdmin).deleteSubscription(qualified("first"));
    }

    @Test
    void deleteAllRemovesEverySubscriptionAndTopic() {
        when(pubSubAdmin.listSubscriptions()).thenReturn(List.of(
                Subscription.newBuilder().setName("projects/p/subscriptions/a").build(),
                Subscription.newBuilder().setName("projects/p/subscriptions/b").build()));
        when(pubSubAdmin.listTopics()).thenReturn(List.of(Topic.newBuilder().setName("projects/p/topics/t").build()));

        cleaner.deleteAllSubscriptions();
        cleaner.deleteAllTopics();

        verify(pubSubAdmin).deleteSubscription(eq("projects/p/subscriptions/a"));
        verify(pubSubAdmin).deleteSubscription(eq("projects/p/subscriptions/b"));
        verify(pubSubAdmin).deleteTopic(eq("projects/p/topics/t"));
    }

    private static String qualified(String subscription) {
        return ProjectSubscriptionName.of(PROJECT, subscription).toString();
    }

    private SubscriptionRequest<PubsubMessage> request(String topic, String subscription) {
        var request = SubscriptionRequest.raw(topic, subscription, message -> { });
        when(pubSubUtil.subscriptionName(request)).thenReturn(subscription);
        return request;
    }
}
