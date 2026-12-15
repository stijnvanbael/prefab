package be.appify.prefab.kafka;

import be.appify.prefab.core.domain.MessageLineage;
import be.appify.prefab.core.domain.MessageLineageHeaders;
import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.logging.LogCapture;
import be.appify.prefab.core.messaging.PayloadTooLargeException;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.EventMigration;
import be.appify.prefab.core.versioning.EventMigrator;
import be.appify.prefab.core.versioning.EventVersions;
import be.appify.prefab.core.versioning.Migration;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.messaging.MessageTracing;
import be.appify.prefab.core.messaging.UnknownEventTypeException;
import org.apache.kafka.common.header.internals.RecordHeaders;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.kafka.support.SendResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.kafka.autoconfigure.DefaultKafkaConsumerFactoryCustomizer;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.core.convert.support.DefaultConversionService;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.kafka.transaction.KafkaTransactionManager;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KafkaConfigurationTest {

    private final KafkaConfiguration configuration = new KafkaConfiguration();

    @Test
    void kafkaConsumerFactoryUsesEarliestOffsetResetByDefault() {
        var kafkaProperties = new KafkaProperties();

        var consumerFactory = configuration.kafkaConsumerFactory(
                kafkaProperties,
                kafkaConnectionDetails(),
                emptyProvider(DefaultKafkaConsumerFactoryCustomizer.class),
                emptyKafkaTransactionManagerProvider(),
                dynamicDeserializer(kafkaProperties),
                "test-app");

        assertEquals("earliest", consumerFactory.getConfigurationProperties().get(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG));
    }

    @Test
    void kafkaConsumerFactoryKeepsConfiguredOffsetReset() {
        var kafkaProperties = new KafkaProperties();
        kafkaProperties.getConsumer().getProperties().put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "latest");

        var consumerFactory = configuration.kafkaConsumerFactory(
                kafkaProperties,
                kafkaConnectionDetails(),
                emptyProvider(DefaultKafkaConsumerFactoryCustomizer.class),
                emptyKafkaTransactionManagerProvider(),
                dynamicDeserializer(kafkaProperties),
                "test-app");

        assertEquals("latest", consumerFactory.getConfigurationProperties().get(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG));
    }

    @Test
    void genericKafkaProducerBeanIsCreated() {
        var producer = configuration.genericKafkaProducer(
                null, new EventRegistry(), new MessageLineage(false), MessageTracing.disabled());

        assertNotNull(producer);
    }

    @Test
    void recovererSkipsDeadLetterPublishingForUnknownEventType() {
        var dltRecoverer = mock(org.springframework.kafka.listener.DeadLetterPublishingRecoverer.class);
        var recoverer = KafkaConfiguration.unknownEventTypeIgnoringRecoverer(dltRecoverer);
        var record = new ConsumerRecord<>("topic", 0, 0L, "key", "value");

        try (var log = LogCapture.of(KafkaConfiguration.class)) {
            recoverer.accept(record, new UnknownEventTypeException("unknown.Type"));

            assertEquals(List.of("Ignoring Kafka message with unknown event type from topic [topic]"), log.messages());
        }

        verify(dltRecoverer, never()).accept(any(), any());
    }

    @Test
    void recovererDelegatesToDeadLetterPublishingForOtherExceptions() {
        var dltRecoverer = mock(org.springframework.kafka.listener.DeadLetterPublishingRecoverer.class);
        var recoverer = KafkaConfiguration.unknownEventTypeIgnoringRecoverer(dltRecoverer);
        var record = new ConsumerRecord<>("topic", 0, 0L, "key", "value");
        var failure = new IllegalArgumentException("boom");

        recoverer.accept(record, failure);

        verify(dltRecoverer).accept(eq(record), eq(failure));
    }

    @Test
    @SuppressWarnings("unchecked")
    void deadLetterPublishingPreservesLineageHeaders() {
        var template = (KafkaTemplate<Object, Object>) mock(KafkaTemplate.class);
        var sent = new AtomicReference<ProducerRecord<Object, Object>>();
        when(template.send(any(ProducerRecord.class))).thenAnswer(invocation -> {
            sent.set(invocation.getArgument(0));
            return completedSend();
        });
        var recoverer = configuration.deadLetterPublishingRecoverer(template, "app", "", new MessageLineage(true));
        var record = new ConsumerRecord<>("topic", 0, 7L, "key", "value");
        record.headers().add(MessageLineageHeaders.MESSAGE_ID, "event-id".getBytes(StandardCharsets.UTF_8));
        record.headers().add(MessageLineageHeaders.CORRELATION_IDS, "origin-id".getBytes(StandardCharsets.UTF_8));

        try (var log = LogCapture.of(KafkaConfiguration.class)) {
            recoverer.accept(record, null, new IllegalStateException("failed"));

            assertEquals(List.of(
                    "Exception processing consumer record at [topic-0@7]. Sending to DLT topic [app.dlt]: "
                            + "java.lang.IllegalStateException"),
                    log.messages());
        }

        assertNotNull(sent.get());
        assertEquals("app.dlt", sent.get().topic());
        assertEquals("event-id", new String(sent.get().headers().lastHeader(MessageLineageHeaders.MESSAGE_ID).value(),
                StandardCharsets.UTF_8));
        assertEquals("origin-id", new String(sent.get().headers().lastHeader(MessageLineageHeaders.CORRELATION_IDS).value(),
                StandardCharsets.UTF_8));
    }

    @Test
    @SuppressWarnings("unchecked")
    void deadLetterPublishingAddsStableFallbackWithoutModifyingSource() {
        var template = (KafkaTemplate<Object, Object>) mock(KafkaTemplate.class);
        var sent = new AtomicReference<ProducerRecord<Object, Object>>();
        when(template.send(any(ProducerRecord.class))).thenAnswer(invocation -> {
            sent.set(invocation.getArgument(0));
            return completedSend();
        });
        var recoverer = configuration.deadLetterPublishingRecoverer(template, "app", "", new MessageLineage(true));
        var record = new ConsumerRecord<>("topic", 0, 7L, "key", "value");
        var listenerHeaders = Map.<String, Object>of(
                KafkaHeaders.RECEIVED_TOPIC, "topic",
                KafkaHeaders.RECEIVED_PARTITION, 0,
                KafkaHeaders.OFFSET, 7L);

        try (var log = LogCapture.of(KafkaConfiguration.class)) {
            recoverer.accept(record, null, new IllegalStateException("failed"));

            assertEquals(1, log.messages().size());
        }

        var expected = KafkaMessageLineage.withFallbackId(listenerHeaders).get(MessageLineageHeaders.MESSAGE_ID);
        assertEquals(expected, new String(sent.get().headers().lastHeader(MessageLineageHeaders.MESSAGE_ID).value(),
                StandardCharsets.UTF_8));
        assertEquals(null, record.headers().lastHeader(MessageLineageHeaders.MESSAGE_ID));
    }

    @Test
    void dynamicDeserializerBeanMigratesMessagesOfAnOlderMajorThroughTheConsumerFactory() {
        var kafkaProperties = new KafkaProperties();
        var eventRegistry = new EventRegistry();
        eventRegistry.register("users", UserCreated.class, JsonFormat.class);
        var formats = SerializationFormats.of(new JsonFormat(JsonMapper.builder().build()));
        var beans = new StaticListableBeanFactory();
        beans.addBean("eventMigrator", new EventMigrator(List.of(new Migrate())));
        var deserializer = configuration.dynamicDeserializer(
                kafkaProperties, formats, eventRegistry, beans.getBeanProvider(EventMigrator.class),
                new MockEnvironment());
        var consumerFactory = configuration.kafkaConsumerFactory(
                kafkaProperties,
                kafkaConnectionDetails(),
                emptyProvider(DefaultKafkaConsumerFactoryCustomizer.class),
                emptyKafkaTransactionManagerProvider(),
                deserializer,
                "test-app");
        var headers = new RecordHeaders();
        headers.add(EventVersions.EVENT_VERSION_HEADER, "1.0.0".getBytes(StandardCharsets.UTF_8));

        var result = consumerFactory.getValueDeserializer()
                .deserialize("users", headers, "{\"firstName\":\"Ada\",\"lastName\":\"Lovelace\"}"
                        .getBytes(StandardCharsets.UTF_8));

        assertEquals(new UserCreated("Ada Lovelace"), result);
    }

    @Test
    void dynamicDeserializerBeanFallsBackToNoMigrationsWithoutAMigratorBean() {
        var kafkaProperties = new KafkaProperties();
        var eventRegistry = new EventRegistry();
        eventRegistry.register("users", UserCreated.class, JsonFormat.class);
        var formats = SerializationFormats.of(new JsonFormat(JsonMapper.builder().build()));

        var deserializer = configuration.dynamicDeserializer(
                kafkaProperties, formats, eventRegistry, emptyProvider(EventMigrator.class), new MockEnvironment());

        var headers = new RecordHeaders();
        headers.add(EventVersions.EVENT_VERSION_HEADER, "2.0.0".getBytes(StandardCharsets.UTF_8));
        assertEquals(new UserCreated("Ada"), deserializer.deserialize("users", headers,
                "{\"fullName\":\"Ada\"}".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void dynamicDeserializerBeanRejectsPayloadsAboveTheConfiguredLimit() {
        var eventRegistry = new EventRegistry();
        eventRegistry.register("users", UserCreated.class, JsonFormat.class);
        var formats = SerializationFormats.of(new JsonFormat(JsonMapper.builder().build()));
        var environment = new MockEnvironment().withProperty("prefab.kafka.max-payload-size", "20B");

        var deserializer = configuration.dynamicDeserializer(new KafkaProperties(), formats, eventRegistry,
                emptyProvider(EventMigrator.class), environment);

        var headers = new RecordHeaders();
        headers.add(EventVersions.EVENT_VERSION_HEADER, "2.0.0".getBytes(StandardCharsets.UTF_8));
        assertEquals(new UserCreated("Ada"), deserializer.deserialize("users", headers,
                "{\"fullName\":\"Ada\"}".getBytes(StandardCharsets.UTF_8)));
        var oversized = "{\"fullName\":\"Ada Lovelace\"}".getBytes(StandardCharsets.UTF_8);
        assertThrows(PayloadTooLargeException.class, () -> deserializer.deserialize("users", headers, oversized));
    }

    @Test
    void dynamicDeserializerBeanAcceptsUpToOneMegabyteByDefault() {
        var eventRegistry = new EventRegistry();
        eventRegistry.register("users", UserCreated.class, JsonFormat.class);
        var formats = SerializationFormats.of(new JsonFormat(JsonMapper.builder().build()));
        var deserializer = configuration.dynamicDeserializer(new KafkaProperties(), formats, eventRegistry,
                emptyProvider(EventMigrator.class), new MockEnvironment());

        assertThrows(PayloadTooLargeException.class, () -> deserializer.deserialize("users", new byte[1024 * 1024 + 1]));
    }

    @Test
    void anOversizedPayloadIsDeadLetteredWithoutRetriesAndWithoutLoggingItsContent() {
        var template = mock(KafkaTemplate.class);
        var sent = new AtomicReference<ProducerRecord<Object, Object>>();
        when(template.send(any(ProducerRecord.class))).thenAnswer(invocation -> {
            sent.set(invocation.getArgument(0));
            return completedSend();
        });
        var recoverer = configuration.deadLetterPublishingRecoverer(template, "app", "", new MessageLineage(false));
        var errorHandler = (DefaultErrorHandler) configuration.defaultKafkaErrorHandler(
                5, 1L, 1.0f, 1L, List.of(""), recoverer);
        var record = new ConsumerRecord<>("users", 0, 3L, "customer-ada@example.com", "ssn-123-45-6789");
        var failure = new PayloadTooLargeException(2_000_000, 1_000_000);

        try (var log = LogCapture.of(KafkaConfiguration.class)) {
            errorHandler.handleOne(failure, record, mock(org.apache.kafka.clients.consumer.Consumer.class),
                    mock(MessageListenerContainer.class));

            assertThat(log.messages()).hasSize(1).allSatisfy(message -> assertThat(message)
                    .contains("users-0@3")
                    .doesNotContain("customer-ada@example.com", "ssn-123-45-6789"));
        }

        assertNotNull(sent.get());
        assertEquals("app.dlt", sent.get().topic());
    }

    // A future that never completes makes DeadLetterPublishingRecoverer wait for its 30 s send timeout.
    @SuppressWarnings("unchecked")
    private static CompletableFuture<SendResult<Object, Object>> completedSend() {
        return CompletableFuture.completedFuture(mock(SendResult.class));
    }

    @Event(topic = "users", version = "2.0.0")
    record UserCreated(String fullName) {
    }

    record UserCreatedV1(String firstName, String lastName) {
    }

    @EventMigration(from = "1", to = "2")
    static class Migrate implements Migration<UserCreatedV1, UserCreated> {
        @Override
        public UserCreated migrate(UserCreatedV1 old) {
            return new UserCreated(old.firstName() + " " + old.lastName());
        }
    }

    private DynamicDeserializer dynamicDeserializer(KafkaProperties kafkaProperties) {
        var eventRegistry = new EventRegistry();
        eventRegistry.register("test-topic", JsonFormat.class);
        return new DynamicDeserializer(
                kafkaProperties,
                SerializationFormats.of(new JsonFormat(JsonMapper.builder().build())),
                eventRegistry,
                EventMigrator.none());
    }

    private KafkaConnectionDetails kafkaConnectionDetails() {
        return () -> List.of("localhost:9092");
    }

    private <T> ObjectProvider<T> emptyProvider(Class<T> type) {
        return new StaticListableBeanFactory().getBeanProvider(type);
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<KafkaTransactionManager<?, ?>> emptyKafkaTransactionManagerProvider() {
        return (ObjectProvider<KafkaTransactionManager<?, ?>>) (ObjectProvider<?>)
                new StaticListableBeanFactory().getBeanProvider(KafkaTransactionManager.class);
    }
}
