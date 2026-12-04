package be.appify.prefab.core.sns;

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

class SnsTopicProvisioningTest {
    @Test
    void startupProvisionsEveryBindingOnSnsOnly() {
        var registry = new EventRegistry();
        registry.register("first", new EventType<Changed<Long>>() {}, JsonFormat.class);
        registry.register("kafka", new EventType<Changed<String>>() {}, JsonFormat.class);
        registry.register("ordinary", String.class, JsonFormat.class);
        var sns = mock(SqsUtil.class);

        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(SnsTopicProvisioningConfiguration.class))
                .withBean(EventRegistry.class, () -> registry)
                .withBean(SqsUtil.class, () -> sns)
                .run(context -> assertThat(context).hasNotFailed());

        verify(sns).ensureTopicExists("first");
        verify(sns).destroy();
        verifyNoMoreInteractions(sns);
    }

    @Event(topic = "first", platform = Event.Platform.SNS_SQS, typeArguments = Long.class)
    @Event(topic = "kafka", platform = Event.Platform.KAFKA, typeArguments = String.class)
    record Changed<T>(T value) {}
}
