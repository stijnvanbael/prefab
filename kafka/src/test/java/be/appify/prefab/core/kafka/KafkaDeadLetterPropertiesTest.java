package be.appify.prefab.core.kafka;

import be.appify.prefab.core.domain.MessageLineage;
import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import be.appify.prefab.core.messaging.PrefabRegistryConfiguration;
import java.util.function.BiFunction;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.Test;
import org.springframework.boot.LazyInitializationBeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class KafkaDeadLetterPropertiesTest {
    // Lazy, so that only the beans a test asks for are created from KafkaConfiguration
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(context -> context.addBeanFactoryPostProcessor(new LazyInitializationBeanFactoryPostProcessor()))
            .withPropertyValues("spring.application.name=shop")
            .withUserConfiguration(Prerequisites.class, KafkaConfiguration.class);

    @Test
    void documentedPropertiesConfigureRetryPolicyOfDefaultErrorHandler() {
        runner.withPropertyValues(
                "prefab.dlt.retries.limit=7",
                "prefab.dlt.retries.minimum-backoff-ms=250",
                "prefab.dlt.retries.maximum-backoff-ms=9000",
                "prefab.dlt.retries.backoff-multiplier=3.0"
        ).run(context -> assertThat(backOffOf(context.getBean("defaultKafkaErrorHandler")))
                .returns(7L, ExponentialBackOffWithMaxRetries::getMaxAttempts)
                .returns(250L, ExponentialBackOffWithMaxRetries::getInitialInterval)
                .returns(9000L, ExponentialBackOffWithMaxRetries::getMaxInterval)
                .returns(3.0, ExponentialBackOffWithMaxRetries::getMultiplier));
    }

    @Test
    void defaultRetryPolicyAppliesWithoutProperties() {
        runner.run(context -> assertThat(backOffOf(context.getBean("defaultKafkaErrorHandler")))
                .returns(5L, ExponentialBackOffWithMaxRetries::getMaxAttempts)
                .returns(1000L, ExponentialBackOffWithMaxRetries::getInitialInterval)
                .returns(30000L, ExponentialBackOffWithMaxRetries::getMaxInterval)
                .returns(1.5, ExponentialBackOffWithMaxRetries::getMultiplier));
    }

    @Test
    void documentedPropertyConfiguresDeadLetterTopic() {
        runner.withPropertyValues("prefab.dlt.topic.name=custom-dlt")
                .run(context -> assertThat(deadLetterTopic(context.getBean(DeadLetterPublishingRecoverer.class)))
                        .isEqualTo("custom-dlt"));
    }

    @Test
    void deadLetterTopicDefaultsToApplicationName() {
        runner.run(context -> assertThat(deadLetterTopic(context.getBean(DeadLetterPublishingRecoverer.class)))
                .isEqualTo("shop.dlt"));
    }

    private static ExponentialBackOffWithMaxRetries backOffOf(Object errorHandler) {
        var tracker = ReflectionTestUtils.getField(errorHandler, "failureTracker");
        return (ExponentialBackOffWithMaxRetries) ReflectionTestUtils.getField(tracker, "backOff");
    }

    @SuppressWarnings("unchecked")
    private static String deadLetterTopic(DeadLetterPublishingRecoverer recoverer) {
        var resolver = (BiFunction<ConsumerRecord<?, ?>, Exception, TopicPartition>)
                ReflectionTestUtils.getField(recoverer, "destinationResolver");
        return resolver.apply(new ConsumerRecord<>("orders", 0, 0L, "key", "value"), new RuntimeException("boom")).topic();
    }

    // Registered before KafkaConfiguration, whose activation depends on the Prefab core beans
    @Configuration(proxyBeanMethods = false)
    static class Prerequisites {
        @Bean
        PrefabCoreConfiguration prefabCoreConfiguration() {
            return mock(PrefabCoreConfiguration.class);
        }

        @Bean
        PrefabRegistryConfiguration prefabRegistryConfiguration() {
            return mock(PrefabRegistryConfiguration.class);
        }

        @Bean
        KafkaTemplate<?, ?> kafkaTemplate() {
            return mock(KafkaTemplate.class);
        }

        @Bean
        MessageLineage messageLineage() {
            return mock(MessageLineage.class);
        }
    }
}
