package be.appify.prefab.core.pubsub;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.domain.EventType;
import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.messaging.EventRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

class PubSubTopicProvisioningTest {
    @Test
    void startupProvisionsEveryBindingOnPubSubOnly() {
        var registry = new EventRegistry();
        registry.register("first", new EventType<Changed<Integer>>() {}, JsonFormat.class);
        registry.register("kafka", new EventType<Changed<String>>() {}, JsonFormat.class);
        registry.register("ordinary", String.class, JsonFormat.class);
        var pubsub = mock(PubSubUtil.class);

        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(PubSubTopicProvisioningConfiguration.class))
                .withBean(EventRegistry.class, () -> registry)
                .withBean(PubSubUtil.class, () -> pubsub)
                .run(context -> assertThat(context).hasNotFailed());

        verify(pubsub).ensureTopicExists("first");
        verifyNoMoreInteractions(pubsub);
    }

    @Event(topic = "first", platform = Event.Platform.PUB_SUB, typeArguments = Integer.class)
    @Event(topic = "kafka", platform = Event.Platform.KAFKA, typeArguments = String.class)
    record Changed<T>(T value) {}
}
