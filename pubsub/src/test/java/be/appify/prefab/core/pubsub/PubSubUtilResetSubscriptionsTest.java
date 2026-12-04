package be.appify.prefab.core.pubsub;

import be.appify.prefab.core.messaging.EventRegistry;
import com.google.cloud.pubsub.v1.Subscriber;
import com.google.cloud.spring.pubsub.PubSubAdmin;
import com.google.cloud.spring.pubsub.core.subscriber.PubSubSubscriberTemplate;
import com.google.pubsub.v1.PubsubMessage;
import com.google.pubsub.v1.Subscription;
import com.google.pubsub.v1.Topic;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link PubSubUtil#suspendSubscriptions()} supports test isolation: it stops delivery, settles in-flight work and
 * hands the requests back, without deleting anything on the broker.
 */
class PubSubUtilResetSubscriptionsTest {
    private final PubSubAdmin admin = mock(PubSubAdmin.class);
    private final PubSubSubscriberTemplate subscriberTemplate = mock(PubSubSubscriberTemplate.class);
    private final Subscriber first = mock(Subscriber.class);
    private final Subscriber second = mock(Subscriber.class);

    @Test
    void suspendStopsEverySubscriberAndReturnsItsRequest() {
        var util = utilWithTwoSubscriptions();

        var requests = util.suspendSubscriptions();

        verify(first).stopAsync();
        verify(second).stopAsync();
        assertThat(requests).extracting(SubscriptionRequest::subscription)
                .containsExactly("subscription", "raw-subscription");
    }

    @Test
    void suspendLeavesTheBrokerUntouched() {
        var util = utilWithTwoSubscriptions();

        util.suspendSubscriptions();

        verify(admin, never()).deleteSubscription(anyString());
        verify(admin, never()).deleteTopic(anyString());
    }

    @Test
    void suspendForgetsTheSubscriptionsUntilTheyAreSubscribedAgain() {
        var util = utilWithTwoSubscriptions();

        var requests = util.suspendSubscriptions();

        assertThat(util.suspendSubscriptions()).isEmpty();
        requests.forEach(request -> util.subscribeWithHandle(request));
        assertThat(util.suspendSubscriptions()).hasSize(2);
        verify(subscriberTemplate, times(4)).subscribe(anyString(), any());
    }

    private PubSubUtil utilWithTwoSubscriptions() {
        when(admin.getTopic(anyString())).thenReturn(Topic.getDefaultInstance());
        when(admin.getSubscription(anyString())).thenReturn(Subscription.getDefaultInstance());
        doReturn(first, second, mock(Subscriber.class), mock(Subscriber.class))
                .when(subscriberTemplate).subscribe(anyString(), any());
        var util = new PubSubUtil("project", "app", "", 5, 1, 1, 1.0f,
                admin, subscriberTemplate, null, new EventRegistry());
        util.subscribe(new SubscriptionRequest<PubsubMessage>("topic", "subscription", PubsubMessage.class, e -> { })
                .withExecutor(Runnable::run));
        util.subscribe(SubscriptionRequest.raw("other-topic", "raw-subscription", message -> { }));
        return util;
    }
}
