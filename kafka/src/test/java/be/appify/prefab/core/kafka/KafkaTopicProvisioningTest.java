package be.appify.prefab.core.kafka;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.domain.EventType;
import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.messaging.EventRegistry;
import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.kafka.core.KafkaAdmin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class KafkaTopicProvisioningTest {
    @Test
    void startupProvisionsEveryPublisherOnlyBindingAndFanOutTargetOnKafka() {
        var registry = new EventRegistry();
        var strings = new EventType<Changed<String>>() {};
        registry.register("first", strings, JsonFormat.class);
        registry.register("second", strings, JsonFormat.class);
        registry.register("pubsub", new EventType<Changed<Integer>>() {}, JsonFormat.class);
        registry.register("second", new EventType<Changed<Double>>() {}, JsonFormat.class);
        registry.register("ordinary", String.class, JsonFormat.class);
        var kafka = mock(KafkaAdmin.class);

        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(KafkaTopicProvisioningConfiguration.class))
                .withBean(EventRegistry.class, () -> registry)
                .withBean(KafkaAdmin.class, () -> kafka)
                .run(context -> assertThat(context).hasNotFailed());

        var topics = ArgumentCaptor.forClass(NewTopic.class);
        verify(kafka, times(2)).createOrModifyTopics(topics.capture());
        assertThat(topics.getAllValues().stream().map(NewTopic::name)).containsExactly("first", "second");
        assertThat(topics.getAllValues()).allSatisfy(topic -> {
            assertThat(topic.numPartitions()).isEqualTo(-1);
            assertThat(topic.replicationFactor()).isEqualTo((short) -1);
        });
    }

    @Test
    void ordinaryApplicationsDoNotChangeTopicProvisioning() {
        var registry = new EventRegistry();
        registry.register("ordinary", String.class, JsonFormat.class);
        var kafka = mock(KafkaAdmin.class);
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(KafkaTopicProvisioningConfiguration.class))
                .withBean(EventRegistry.class, () -> registry)
                .withBean(KafkaAdmin.class, () -> kafka)
                .run(context -> assertThat(context).hasNotFailed());
        verify(kafka, never()).createOrModifyTopics(any(NewTopic[].class));
    }

    @Event(topic = {"first", "second"}, platform = Event.Platform.KAFKA, typeArguments = String.class)
    @Event(topic = "pubsub", platform = Event.Platform.PUB_SUB, typeArguments = Integer.class)
    @Event(topic = "second", platform = Event.Platform.KAFKA, typeArguments = Double.class)
    record Changed<T>(T value) {}
}
