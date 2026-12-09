package be.appify.prefab.test.inmemory.messaging;

import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.kafka.DynamicDeserializer;
import be.appify.prefab.kafka.DynamicSerializer;
import be.appify.prefab.pubsub.PubSubDeserializer;
import be.appify.prefab.pubsub.PubSubMessageEncoder;
import be.appify.prefab.pubsub.PubSubSerializer;
import be.appify.prefab.sns.SnsMessageEncoder;
import be.appify.prefab.sns.SnsSerializer;
import be.appify.prefab.sns.SqsDeserializer;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

/** Adapts the active platform serializers for event conformance tests and the in-memory event bus. */
@AutoConfiguration(after = InMemoryMessagingAutoConfiguration.class, afterName = {
        "be.appify.prefab.kafka.KafkaConfiguration",
        "be.appify.prefab.pubsub.PubSubConfiguration",
        "be.appify.prefab.sns.SnsConfiguration"
})
@ConditionalOnBean(EventRegistry.class)
public class TestMessageCodecAutoConfiguration {

    /** Constructs the platform-codec auto-configuration. */
    public TestMessageCodecAutoConfiguration() {
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass({DynamicSerializer.class, DynamicDeserializer.class})
    @ConditionalOnBean({DynamicSerializer.class, DynamicDeserializer.class})
    static class Kafka {
        @Bean
        KafkaMessageCodec kafkaMessageCodec(
                DynamicSerializer serializer, DynamicDeserializer deserializer, EventRegistry eventRegistry) {
            return new KafkaMessageCodec(serializer, deserializer, eventRegistry);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass({PubSubSerializer.class, PubSubDeserializer.class})
    @ConditionalOnBean({PubSubSerializer.class, PubSubDeserializer.class})
    static class PubSub {
        @Bean
        PubSubMessageCodec pubSubMessageCodec(
                PubSubSerializer serializer, PubSubDeserializer deserializer, EventRegistry eventRegistry) {
            return new PubSubMessageCodec(new PubSubMessageEncoder(serializer, eventRegistry::keyFor),
                    deserializer, eventRegistry);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass({SnsSerializer.class, SqsDeserializer.class})
    @ConditionalOnBean({SnsSerializer.class, SqsDeserializer.class})
    static class Sns {
        @Bean
        SnsMessageCodec snsMessageCodec(
                SnsSerializer serializer, SqsDeserializer deserializer, EventRegistry eventRegistry, JsonMapper jsonMapper) {
            return new SnsMessageCodec(new SnsMessageEncoder(serializer), deserializer, eventRegistry, jsonMapper);
        }
    }
}
