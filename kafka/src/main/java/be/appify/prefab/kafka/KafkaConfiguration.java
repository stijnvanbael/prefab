package be.appify.prefab.kafka;

import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import be.appify.prefab.core.format.FormatConfiguration;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.core.domain.MessageLineage;
import be.appify.prefab.core.versioning.EventMigrator;
import be.appify.prefab.core.util.Classes;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.messaging.FailureSummary;
import be.appify.prefab.core.messaging.MessageTracing;
import be.appify.prefab.core.messaging.PayloadLimit;
import be.appify.prefab.core.messaging.PrefabRegistryConfiguration;
import be.appify.prefab.core.messaging.UnknownEventTypeException;
import com.google.common.collect.Streams;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.kafka.autoconfigure.ConcurrentKafkaListenerContainerFactoryConfigurer;
import org.springframework.boot.kafka.autoconfigure.DefaultKafkaConsumerFactoryCustomizer;
import org.springframework.boot.kafka.autoconfigure.DefaultKafkaProducerFactoryCustomizer;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.kafka.autoconfigure.KafkaConfigBuilder;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.config.ContainerCustomizer;
import org.springframework.kafka.config.KafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.ConcurrentMessageListenerContainer;
import org.springframework.kafka.listener.ConsumerRecordRecoverer;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import org.springframework.kafka.transaction.KafkaTransactionManager;

import static be.appify.prefab.kafka.KafkaUtil.DEFAULT_NOT_RETRYABLE;
import static org.apache.commons.lang3.StringUtils.isEmpty;

/**
 * Configuration class for setting up Kafka producer and consumer factories, listener container factory, and error handling with dead-letter
 * publishing.
 */
@AutoConfiguration(after = PrefabRegistryConfiguration.class)
@ConditionalOnClass(KafkaListenerContainerFactory.class)
@ConditionalOnBean({PrefabCoreConfiguration.class, PrefabRegistryConfiguration.class})
@Import(FormatConfiguration.class)
public class KafkaConfiguration {

    private static final Logger log = LoggerFactory.getLogger(KafkaConfiguration.class);

    /** Constructs a new KafkaConfiguration. */
    public KafkaConfiguration() {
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
            ObjectProvider<EventMigrator> eventMigrator,
            Environment environment
    ) {
        var payloadLimit = PayloadLimit.configured(environment, "prefab.kafka.max-payload-size",
                DynamicDeserializer.DEFAULT_MAX_PAYLOAD_SIZE);
        return new DynamicDeserializer(kafkaProperties, formats, eventRegistry,
                eventMigrator.getIfAvailable(EventMigrator::none), payloadLimit);
    }

    @Bean
    @ConditionalOnMissingBean(ProducerFactory.class)
    ProducerFactory<Object, Object> kafkaProducerFactory(
            KafkaProperties kafkaProperties,
            DynamicSerializer serializer,
            KafkaConnectionDetails connectionDetails,
            ObjectProvider<DefaultKafkaProducerFactoryCustomizer> customizers,
            @Value("${spring.application.name}") String applicationName,
            @Value("${kafka.transactions.enabled:true}") boolean transactionsEnabled
    ) {
        var properties = KafkaConfigBuilder.of(kafkaProperties).producer().build();
        properties.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, connectionDetails.getProducer().getBootstrapServers());

        var factory = new DefaultKafkaProducerFactory<>(properties, serializer, serializer);
        if (transactionsEnabled) {
            factory.setTransactionIdPrefix(kafkaProperties.getProducer().getTransactionIdPrefix() != null
                    ? kafkaProperties.getProducer().getTransactionIdPrefix()
                    : "%s-%s".formatted(applicationName, UUID.randomUUID().toString()));
        }
        factory.setMaxAge(Duration.ofDays(21));
        customizers.orderedStream().forEach(customizer -> customizer.customize(factory));
        return factory;
    }

    @Bean
    @ConditionalOnMissingBean(KafkaTemplate.class)
    KafkaTemplate<?, ?> kafkaTemplate(ProducerFactory<Object, Object> kafkaProducerFactory) {
        var template = new KafkaTemplate<>(kafkaProducerFactory);
        template.setAllowNonTransactional(true);
        return template;
    }

    @Bean
    @ConditionalOnMissingBean(GenericKafkaProducer.class)
    @SuppressWarnings("unchecked")
    GenericKafkaProducer genericKafkaProducer(
            KafkaTemplate<?, ?> kafkaTemplate,
            EventRegistry eventRegistry,
            MessageLineage messageLineage,
            MessageTracing messageTracing
    ) {
        return new GenericKafkaProducer(
                (KafkaTemplate<String, Object>) kafkaTemplate, eventRegistry, messageLineage, messageTracing);
    }

    @Bean
    @ConditionalOnMissingBean(KafkaListenerContainerFactory.class)
    ConcurrentKafkaListenerContainerFactory<Object, Object> kafkaListenerContainerFactory(
            ConcurrentKafkaListenerContainerFactoryConfigurer configurer,
            ConsumerFactory<Object, Object> kafkaConsumerFactory,
            ObjectProvider<KafkaTransactionManager<?, ?>> kafkaTransactionManager,
            ObjectProvider<CommonErrorHandler> dltErrorHandler,
            ObjectProvider<ContainerCustomizer<Object, Object, ConcurrentMessageListenerContainer<Object, Object>>> kafkaContainerCustomizer
    ) {
        var factory = new ConcurrentKafkaListenerContainerFactory<>();
        kafkaTransactionManager.ifAvailable(tm ->
                factory.getContainerProperties().setKafkaAwareTransactionManager(tm));

        configurer.configure(factory, kafkaConsumerFactory);
        kafkaContainerCustomizer.ifAvailable(factory::setContainerCustomizer);
        dltErrorHandler.ifAvailable(factory::setCommonErrorHandler);
        return factory;
    }

    @Bean
    ConsumerFactory<?, ?> kafkaConsumerFactory(
            KafkaProperties kafkaProperties,
            KafkaConnectionDetails connectionDetails,
            ObjectProvider<DefaultKafkaConsumerFactoryCustomizer> customizers,
            ObjectProvider<KafkaTransactionManager<?, ?>> kafkaTransactionManager,
            DynamicDeserializer dynamicDeserializer,
            @Value("${spring.application.name}") String applicationName
    ) {
        var properties = KafkaConfigBuilder.of(kafkaProperties).consumer().build();
        properties.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, connectionDetails.getConsumer().getBootstrapServers());
        properties.putIfAbsent(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        properties.putIfAbsent(ConsumerConfig.GROUP_ID_CONFIG, applicationName);
        kafkaTransactionManager.ifAvailable(ignored ->
                properties.putIfAbsent(ConsumerConfig.ISOLATION_LEVEL_CONFIG,
                        KafkaProperties.IsolationLevel.READ_COMMITTED.name()));
        var deserializer = new ErrorHandlingDeserializer<>(dynamicDeserializer);
        deserializer.configure(properties, false);
        var factory = new DefaultKafkaConsumerFactory<>(properties, new StringDeserializer(), deserializer);
        customizers.orderedStream().forEach(customizer -> customizer.customize(factory));
        return factory;
    }

    @Bean
    @ConditionalOnMissingBean(name = "defaultKafkaErrorHandler")
    @SuppressWarnings("unchecked")
    CommonErrorHandler defaultKafkaErrorHandler(
            @Value("${prefab.dlt.retries.limit:5}") Integer maxRetries,
            @Value("${prefab.dlt.retries.minimum-backoff-ms:1000}") Long minimumBackoff,
            @Value("${prefab.dlt.retries.backoff-multiplier:1.5}") Float backoffMultiplier,
            @Value("${prefab.dlt.retries.maximum-backoff-ms:30000}") Long maximumBackoff,
            @Value("#{'${prefab.dlt.non-retryable-exceptions:}'.split(',')}") List<String> nonRetryableExceptions,
            DeadLetterPublishingRecoverer deadLetterPublishingRecoverer
    ) {
        var backoff = new ExponentialBackOffWithMaxRetries(maxRetries);
        backoff.setInitialInterval(minimumBackoff);
        backoff.setMultiplier(backoffMultiplier);
        backoff.setMaxInterval(maximumBackoff);
        var recoverer = unknownEventTypeIgnoringRecoverer(deadLetterPublishingRecoverer);
        var errorHandler = new DefaultErrorHandler(recoverer, backoff);
        var customExceptions = nonRetryableExceptions.stream()
                .filter(name -> !name.isBlank())
                .map(Classes::classWithName);
        var notRetryable = Streams.concat(DEFAULT_NOT_RETRYABLE.stream(), customExceptions)
                .toArray(Class[]::new);
        errorHandler.addNotRetryableExceptions(notRetryable);
        return errorHandler;
    }

    static ConsumerRecordRecoverer unknownEventTypeIgnoringRecoverer(
            DeadLetterPublishingRecoverer deadLetterPublishingRecoverer
    ) {
        return (record, e) -> {
            if (isUnknownEventType(e)) {
                log.warn("Ignoring Kafka message with unknown event type from topic [{}]", record.topic());
            } else {
                deadLetterPublishingRecoverer.accept(record, e);
            }
        };
    }

    private static boolean isUnknownEventType(Throwable e) {
        while (e != null) {
            if (e instanceof UnknownEventTypeException) {
                return true;
            }
            e = e.getCause();
        }
        return false;
    }

    @Bean
    @ConditionalOnMissingBean
    DeadLetterPublishingRecoverer deadLetterPublishingRecoverer(
            KafkaTemplate<?, ?> kafkaTemplate,
            @Value("${spring.application.name}") String applicationName,
            @Value("${prefab.dlt.topic.name:}") String deadLetterTopicName,
            MessageLineage messageLineage
    ) {
        var deadLetterTopic = !isEmpty(deadLetterTopicName) ? deadLetterTopicName : applicationName + ".dlt";
        var recoverer = new DeadLetterPublishingRecoverer(
                Map.of(Object.class, kafkaTemplate),
                (record, ex) -> new TopicPartition(deadLetterTopic, -1)
        ) {
            @Override
            public void accept(ConsumerRecord<?, ?> record, Consumer<?, ?> consumer, Exception exception) {
                // The key and value are left out: they can contain personal data. The record is on the DLT.
                log.error("Exception processing consumer record at [{}-{}@{}]. Sending to DLT topic [{}]: {}",
                        record.topic(), record.partition(), record.offset(), deadLetterTopic,
                        FailureSummary.of(exception));
                try {
                    super.accept(record, consumer, exception);
                } catch (Exception e) {
                    log.error("Failed to send record to DLT topic [{}].", deadLetterTopic, e);
                }
            }
        };
        KafkaMessageLineage.configureDeadLetterHeaders(recoverer, messageLineage);
        return recoverer;
    }
}
