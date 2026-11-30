package be.appify.prefab.core.stream;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StreamPublisherTest {

    private final StreamPublisher publisher = new StreamPublisher() {
    };

    @Test
    void deliversMessagesToSubscribersOfTheSameId() {
        var received = new ArrayList<StreamMessage>();
        publisher.subscribe("1", received::add);
        var message = new StreamMessage("token", "hello", false);

        publisher.publish("1", message);

        assertThat(received).containsExactly(message);
    }

    @Test
    void doesNotDeliverMessagesOfOtherIds() {
        var received = new ArrayList<StreamMessage>();
        publisher.subscribe("1", received::add);

        publisher.publish("2", new StreamMessage("token", "hello", false));

        assertThat(received).isEmpty();
    }

    @Test
    void deliversToEverySubscriber() {
        var first = new ArrayList<StreamMessage>();
        var second = new ArrayList<StreamMessage>();
        publisher.subscribe("1", first::add);
        publisher.subscribe("1", second::add);

        publisher.publish("1", new StreamMessage("token", "hello", false));

        assertThat(first).hasSize(1);
        assertThat(second).hasSize(1);
    }

    @Test
    void stopsDeliveringAfterCancel() {
        var received = new ArrayList<StreamMessage>();
        var subscription = publisher.subscribe("1", received::add);

        subscription.cancel();
        subscription.cancel();
        publisher.publish("1", new StreamMessage("token", "hello", false));

        assertThat(received).isEmpty();
    }

    @Test
    void endsAllSubscriptionsAfterATerminalMessage() {
        var received = new ArrayList<StreamMessage>();
        publisher.subscribe("1", received::add);

        publisher.publish("1", new StreamMessage("token", "last", true));
        publisher.publish("1", new StreamMessage("token", "ignored", false));

        assertThat(received).extracting(StreamMessage::data).containsExactly("last");
    }

    @Test
    void cancelsAFailingSubscriberWithoutAffectingTheOthers() {
        var received = new ArrayList<StreamMessage>();
        var failures = new ArrayList<String>();
        publisher.subscribe("1", message -> {
            failures.add("failed");
            throw new IllegalStateException("closed");
        });
        publisher.subscribe("1", received::add);

        publisher.publish("1", new StreamMessage("token", "one", false));
        publisher.publish("1", new StreamMessage("token", "two", false));

        assertThat(failures).hasSize(1);
        assertThat(received).extracting(StreamMessage::data).isEqualTo(List.of("one", "two"));
    }
}
