package be.appify.prefab.core.sns;

import be.appify.prefab.core.messaging.EventRegistry;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.util.backoff.ExponentialBackOff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class SqsUtilDeadLetterPropertiesTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withPropertyValues("spring.application.name=shop")
            .withBean(SnsClient.class, () -> mock(SnsClient.class))
            .withBean(SqsAsyncClient.class, () -> mock(SqsAsyncClient.class))
            .withBean(SqsDeserializer.class, () -> mock(SqsDeserializer.class))
            .withBean(EventRegistry.class, EventRegistry::new)
            .withBean(SqsUtil.class);

    @Test
    void documentedPropertiesConfigureDeadLetterTopicAndRetryPolicy() {
        runner.withPropertyValues(
                "prefab.dlt.topic.name=custom-dlt",
                "prefab.dlt.retries.limit=7",
                "prefab.dlt.retries.minimum-backoff-ms=250",
                "prefab.dlt.retries.maximum-backoff-ms=9000",
                "prefab.dlt.retries.backoff-multiplier=3.0"
        ).run(context -> {
            var util = context.getBean(SqsUtil.class);
            var backOff = (ExponentialBackOff) util.retryTemplate().getRetryPolicy().getBackOff();

            assertThat(util.deadLetterQueueName()).isEqualTo("custom-dlt");
            assertThat(backOff.getMaxAttempts()).isEqualTo(7);
            assertThat(backOff.getInitialInterval()).isEqualTo(250);
            assertThat(backOff.getMaxInterval()).isEqualTo(9000);
            assertThat(backOff.getMultiplier()).isEqualTo(3.0);
        });
    }

    @Test
    void defaultsApplyWithoutProperties() {
        runner.run(context -> {
            var util = context.getBean(SqsUtil.class);
            var backOff = (ExponentialBackOff) util.retryTemplate().getRetryPolicy().getBackOff();

            assertThat(util.deadLetterQueueName()).isEqualTo("shop.dlt");
            assertThat(backOff.getMaxAttempts()).isEqualTo(5);
            assertThat(backOff.getInitialInterval()).isEqualTo(1000);
            assertThat(backOff.getMaxInterval()).isEqualTo(30000);
            assertThat(backOff.getMultiplier()).isEqualTo(1.5);
        });
    }
}
