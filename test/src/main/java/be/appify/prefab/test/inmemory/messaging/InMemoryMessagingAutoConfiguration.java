package be.appify.prefab.test.inmemory.messaging;

import be.appify.prefab.avro.format.SchemaRegistrySupport;
import be.appify.prefab.core.domain.DomainEventDispatcher;
import be.appify.prefab.core.domain.EventType;
import be.appify.prefab.core.domain.MessageLineage;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.messaging.PrefabRegistryConfiguration;
import be.appify.prefab.core.spring.MessageLineageConfiguration;
import be.appify.prefab.core.versioning.EventMigrator;
import be.appify.prefab.kafka.DynamicDeserializer;
import be.appify.prefab.kafka.DynamicSerializer;
import be.appify.prefab.pubsub.PubSubDeserializer;
import be.appify.prefab.pubsub.PubSubMessageDecoder;
import be.appify.prefab.pubsub.PubSubMessageEncoder;
import be.appify.prefab.pubsub.PubSubSerializer;
import be.appify.prefab.pubsub.PubSubSubscriptions;
import be.appify.prefab.sns.SnsMessageEncoder;
import be.appify.prefab.sns.SnsSerializer;
import be.appify.prefab.sns.SqsDeserializer;
import be.appify.prefab.sns.SqsMessageDecoder;
import be.appify.prefab.sns.SqsSubscriptions;
import be.appify.prefab.test.inmemory.InMemoryTestAutoConfiguration;
import com.google.cloud.spring.pubsub.PubSubAdmin;
import io.awspring.cloud.sns.core.SnsTemplate;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Registers the in-memory event bus when {@code prefab.test.containers} is {@code false}.
 * <p>
 * The bus becomes the dispatcher of every registered event type and delivers events to the generated
 * {@code @KafkaListener} consumers, replacing the Kafka transport that is switched off in this mode.
 */
@AutoConfiguration(after = PrefabRegistryConfiguration.class)
@Import(MessageLineageConfiguration.class)
@Conditional(InMemoryTestAutoConfiguration.InMemoryModeCondition.class)
@ConditionalOnBean(EventRegistry.class)
public class InMemoryMessagingAutoConfiguration {

    /** Constructs a new InMemoryMessagingAutoConfiguration. */
    public InMemoryMessagingAutoConfiguration() {
    }

    @Bean
    @ConditionalOnMissingBean
    InMemoryEventBus inMemoryEventBus(
            EventRegistry eventRegistry,
            ObjectProvider<MessageCodec> codecs,
            ObjectProvider<PlatformTransactionManager> transactionManager,
            MessageLineage messageLineage
    ) {
        var outsideTransaction = transactionManager.getIfAvailable() instanceof PlatformTransactionManager manager
                ? notSupported(manager) : TransactionOperations.withoutTransaction();
        return new InMemoryEventBus(eventRegistry, codecs.orderedStream().toList(), outsideTransaction, messageLineage);
    }

    @Bean
    DomainEventDispatcher inMemoryEventDispatcher(InMemoryEventBus bus) {
        return new DomainEventDispatcher() {
            @Override
            public boolean canDispatch(Class<?> eventType) {
                return bus.canDispatch(eventType);
            }

            @Override
            public boolean canDispatch(EventType<?> eventType) {
                return bus.canDispatch(eventType);
            }

            @Override
            public void dispatch(Object event, String... topicOverrides) {
                bus.dispatch(event, topicOverrides);
            }
        };
    }

    private static TransactionOperations notSupported(PlatformTransactionManager manager) {
        var template = new TransactionTemplate(manager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_NOT_SUPPORTED);
        return template;
    }

    /** Kafka support: the production serializers and the subscription of {@code @KafkaListener} methods. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass({KafkaListener.class, DynamicSerializer.class})
    @EnableConfigurationProperties(KafkaProperties.class)
    static class KafkaMessaging {

        @Bean
        static BeanPostProcessor inMemorySchemaRegistryProperties() {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) {
                    if (bean instanceof KafkaProperties kafkaProperties) {
                        useMockSchemaRegistry(kafkaProperties);
                    }
                    return bean;
                }
            };
        }

        @Bean
        @ConditionalOnMissingBean(DynamicSerializer.class)
        DynamicSerializer dynamicSerializer(
                KafkaProperties kafkaProperties,
                SerializationFormats formats,
                EventRegistry eventRegistry
        ) {
            return new DynamicSerializer(kafkaProperties, formats, eventRegistry);
        }

        @Bean
        @ConditionalOnMissingBean(DynamicDeserializer.class)
        DynamicDeserializer dynamicDeserializer(
                KafkaProperties kafkaProperties,
                SerializationFormats formats,
                EventRegistry eventRegistry,
                ObjectProvider<EventMigrator> eventMigrator
        ) {
            return new DynamicDeserializer(kafkaProperties, formats, eventRegistry,
                    eventMigrator.getIfAvailable(EventMigrator::none));
        }

        @Bean
        KafkaMessageCodec kafkaMessageCodec(
                DynamicSerializer serializer,
                DynamicDeserializer deserializer,
                EventRegistry eventRegistry
        ) {
            return new KafkaMessageCodec(serializer, deserializer, eventRegistry);
        }

        @Bean
        static KafkaListenerSubscriber kafkaListenerSubscriber(ObjectProvider<InMemoryEventBus> bus) {
            return new KafkaListenerSubscriber(bus);
        }

        // Apply after property binding and before any dependent serde bean can use a real registry.
        private static void useMockSchemaRegistry(KafkaProperties kafkaProperties) {
            useMockSchemaRegistry(kafkaProperties.getProperties());
            useMockSchemaRegistry(kafkaProperties.getProducer().getProperties());
            useMockSchemaRegistry(kafkaProperties.getConsumer().getProperties());
            useMockSchemaRegistry(kafkaProperties.getStreams().getProperties());
        }

        private static void useMockSchemaRegistry(Map<String, String> properties) {
            // Only compile-time constants are used, so prefab-avro stays optional here.
            properties.put(SchemaRegistrySupport.SCHEMA_REGISTRY_URL, SchemaRegistrySupport.MOCK_SCHEMA_REGISTRY_URL);
            properties.put(SchemaRegistrySupport.MOCK_SCHEMA_REGISTRY_ENABLED, Boolean.TRUE.toString());
        }
    }

    /** Pub/Sub support: the production serializers and subscriptions of generated Pub/Sub subscribers. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass({PubSubAdmin.class, PubSubSerializer.class})
    static class PubSubMessaging {

        @Bean
        @ConditionalOnMissingBean(PubSubSerializer.class)
        PubSubSerializer pubSubSerializer(
                SerializationFormats formats,
                EventRegistry eventRegistry
        ) {
            return new PubSubSerializer(formats, eventRegistry);
        }

        @Bean
        @ConditionalOnMissingBean(PubSubDeserializer.class)
        PubSubDeserializer pubSubDeserializer(
                SerializationFormats formats,
                EventRegistry eventRegistry,
                ObjectProvider<EventMigrator> eventMigrator,
                JsonMapper jsonMapper
        ) {
            return new PubSubDeserializer(formats, eventRegistry,
                    eventMigrator.getIfAvailable(EventMigrator::none), jsonMapper);
        }

        @Bean
        PubSubMessageCodec pubSubMessageCodec(
                PubSubSerializer serializer,
                PubSubDeserializer deserializer,
                EventRegistry eventRegistry
        ) {
            return new PubSubMessageCodec(new PubSubMessageEncoder(serializer, eventRegistry::keyFor),
                    deserializer, eventRegistry);
        }

        @Bean
        @ConditionalOnMissingBean(PubSubSubscriptions.class)
        InMemoryPubSubSubscriptions inMemoryPubSubSubscriptions(
                ObjectProvider<InMemoryEventBus> bus,
                PubSubDeserializer deserializer,
                EventRegistry eventRegistry
        ) {
            return new InMemoryPubSubSubscriptions(bus, new PubSubMessageDecoder(deserializer, eventRegistry));
        }
    }

    /** SNS/SQS support: the production serializers and subscriptions of generated SQS subscribers. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass({SnsTemplate.class, SnsSerializer.class})
    static class SnsMessaging {

        @Bean
        @ConditionalOnMissingBean(SnsSerializer.class)
        SnsSerializer snsSerializer(
                SerializationFormats formats,
                EventRegistry eventRegistry
        ) {
            return new SnsSerializer(formats, eventRegistry);
        }

        @Bean
        @ConditionalOnMissingBean(SqsDeserializer.class)
        SqsDeserializer sqsDeserializer(
                SerializationFormats formats,
                EventRegistry eventRegistry,
                ObjectProvider<EventMigrator> eventMigrator,
                JsonMapper jsonMapper
        ) {
            return new SqsDeserializer(formats, eventRegistry,
                    eventMigrator.getIfAvailable(EventMigrator::none), jsonMapper);
        }

        @Bean
        SnsMessageCodec snsMessageCodec(
                SnsSerializer serializer,
                SqsDeserializer deserializer,
                EventRegistry eventRegistry,
                JsonMapper jsonMapper
        ) {
            return new SnsMessageCodec(new SnsMessageEncoder(serializer), deserializer, eventRegistry, jsonMapper);
        }

        @Bean
        @ConditionalOnMissingBean(SqsSubscriptions.class)
        InMemorySqsSubscriptions inMemorySqsSubscriptions(
                ObjectProvider<InMemoryEventBus> bus,
                SqsDeserializer deserializer
        ) {
            return new InMemorySqsSubscriptions(bus, new SqsMessageDecoder(deserializer));
        }
    }
}
