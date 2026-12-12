package be.appify.prefab.sns;

import be.appify.prefab.core.logging.LogCapture;
import be.appify.prefab.core.serialization.EventSubscriptionNames;
import be.appify.prefab.core.domain.MessageLineage;
import be.appify.prefab.core.domain.MessageLineageHeaders;
import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.messaging.PayloadLimit;
import be.appify.prefab.core.versioning.EventMigrator;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.CreateTopicRequest;
import software.amazon.awssdk.services.sns.model.CreateTopicResponse;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.DeleteMessageResponse;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue;
import software.amazon.awssdk.services.sqs.model.MessageSystemAttributeName;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SqsUtilTest {

    private LogCapture log;

    // Several tests make a consumer fail on purpose; SqsUtil logs it by design and the build log stays free of it.
    @BeforeEach
    void captureLogs() {
        log = LogCapture.of(SqsUtil.class);
    }

    @AfterEach
    void releaseLogs() {
        log.close();
    }
    private static final SnsClient UNUSED_SNS_CLIENT = null;
    private static final SqsAsyncClient UNUSED_SQS_CLIENT = null;
    private static final SqsDeserializer UNUSED_SQS_DESERIALIZER = null;

    @Test
    void tryTopicForTypeReturnsEmptyWhenNoTopicMatches() {
        var sqsUtil = sqsUtil(new EventRegistry());

        assertEquals(Optional.empty(), sqsUtil.tryTopicForType(UnmappedEvent.class));
    }

    @Test
    void topicForTypeResolvesPermittedSealedSubtype() {
        var eventRegistry = new EventRegistry();
        var sqsUtil = sqsUtil(eventRegistry);
        eventRegistry.register("parent-topic", ParentEvent.class, JsonFormat.class);

        // ChildEvent is a permitted subtype of sealed ParentEvent — registered automatically
        assertEquals("parent-topic", sqsUtil.topicForType(ChildEvent.class));
    }

    @Test
    void topicForTypeThrowsWhenMultipleTopicsRegistered() {
        var eventRegistry = new EventRegistry();
        var sqsUtil = sqsUtil(eventRegistry);
        eventRegistry.register("topic1", AmbiguousEvent.class, JsonFormat.class);
        eventRegistry.register("topic2", AmbiguousEvent.class, JsonFormat.class);

        assertThrows(IllegalStateException.class, () -> sqsUtil.topicForType(AmbiguousEvent.class));
    }

    @Test
    void ensureTopicExistsCreatesFifoTopicWhenPartitioningIsEnabled() {
        var snsClient = mock(SnsClient.class);
        when(snsClient.createTopic(any(CreateTopicRequest.class))).thenReturn(
                CreateTopicResponse.builder().topicArn("arn:aws:sns:us-east-1:000000000000:orders.fifo").build());
        var sqsUtil = new SqsUtil(
                "app", "", 5, 1000, 30000, 1.5, snsClient, UNUSED_SQS_CLIENT, UNUSED_SQS_DESERIALIZER,
                new EventRegistry());

        assertEquals("arn:aws:sns:us-east-1:000000000000:orders.fifo", sqsUtil.ensureTopicExists("orders", true));
        verify(snsClient).createTopic(argThat((CreateTopicRequest request) ->
                request.name().equals("orders.fifo")
                        && request.attributes().get("FifoTopic").equals("true")
                        && request.attributes().get("ContentBasedDeduplication").equals("false")));
    }

    @ParameterizedTest
    @CsvSource({
            "showcase.customer-registered, false, showcase-customer-registered",
            "showcase.order, true, showcase-order.fifo",
            "showcase.order.fifo, false, showcase-order.fifo",
            "orders_v2-eu, false, orders_v2-eu"})
    void ensureTopicExistsReplacesCharactersThatSnsDoesNotAllowInTopicNames(
            String topic, boolean fifo, String expectedName
    ) {
        var snsClient = mock(SnsClient.class);
        when(snsClient.createTopic(any(CreateTopicRequest.class))).thenReturn(
                CreateTopicResponse.builder().topicArn("arn:aws:sns:us-east-1:000000000000:" + expectedName).build());
        var sqsUtil = new SqsUtil(
                "app", "", 5, 1000, 30000, 1.5, snsClient, UNUSED_SQS_CLIENT, UNUSED_SQS_DESERIALIZER,
                new EventRegistry());

        sqsUtil.ensureTopicExists(topic, fifo);

        verify(snsClient).createTopic(argThat((CreateTopicRequest request) -> request.name().equals(expectedName)));
    }

    @Test
    void sanitizedNamesAreLoggedOncePerNameAndNeverAsWarnings() {
        var snsClient = mock(SnsClient.class);
        when(snsClient.createTopic(any(CreateTopicRequest.class))).thenReturn(
                CreateTopicResponse.builder().topicArn("arn:aws:sns:us-east-1:000000000000:topic").build());
        var sqsUtil = new SqsUtil(
                "app", "", 5, 1000, 30000, 1.5, snsClient, UNUSED_SQS_CLIENT, UNUSED_SQS_DESERIALIZER,
                new EventRegistry());
        var logger = (Logger) LoggerFactory.getLogger(SqsUtil.class);
        var previousLevel = logger.getLevel();
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        logger.setLevel(Level.DEBUG);
        try {
            sqsUtil.ensureTopicExists("showcase.order", true);
            sqsUtil.ensureTopicExists("showcase.order", true);
            sqsUtil.ensureTopicExists("orders", false);

            assertThat(appender.list).singleElement().satisfies(event -> {
                assertThat(event.getLevel()).isEqualTo(Level.DEBUG);
                assertThat(event.getFormattedMessage()).contains("[showcase.order.fifo]", "[showcase-order.fifo]");
            });
        } finally {
            logger.detachAppender(appender);
            logger.setLevel(previousLevel);
        }
    }

    @Test
    void metadataConsumerDecidesWhenTheMessageIsDeleted() {
        var sqsClient = deletingClient();
        var deserializer = deserializerFor("{\"value\":1}", Map.of("prefab-message-id", "m-1"));
        when(deserializer.deserialize("topic", "body", UnmappedEvent.class)).thenReturn(new UnmappedEvent());
        var sqsUtil = sqsUtil(sqsClient, deserializer);
        var received = new ArrayList<SqsMessageMetadata>();
        var acknowledgements = new ArrayList<SqsMessageConsumer.Acknowledgement>();
        var request = new SqsSubscriptionRequest<>("topic", "queue", UnmappedEvent.class, event -> {
        }).withMessageConsumer((event, metadata, acknowledgement) -> {
            received.add(metadata);
            acknowledgements.add(acknowledgement);
        });

        sqsUtil.processMessage(request, "queue-url", message("body", "1700000000000", "group-7"));

        verify(sqsClient, never()).deleteMessage(any(DeleteMessageRequest.class));
        acknowledgements.getFirst().acknowledge();
        verify(sqsClient).deleteMessage(any(DeleteMessageRequest.class));
        var metadata = received.getFirst();
        assertEquals("sqs-1", metadata.messageId());
        assertEquals("m-1", metadata.attributes().get("prefab-message-id"));
        assertEquals(java.time.Instant.ofEpochMilli(1_700_000_000_000L), metadata.sentTimestamp());
        assertEquals(Optional.of("group-7"), metadata.messageGroupId());
    }

    @Test
    void lineageConsumerKeepsTheSameInternalIdAcrossRetriesAndAcknowledgesOnSuccess() {
        var sqsClient = deletingClient();
        var deserializer = deserializerFor("{\"value\":1}", Map.of());
        when(deserializer.deserialize("topic", "body", UnmappedEvent.class)).thenReturn(new UnmappedEvent());
        var sqsUtil = sqsUtil(sqsClient, deserializer);
        var ids = new ArrayList<String>();
        var request = new SqsSubscriptionRequest<>("topic", "queue", UnmappedEvent.class, event -> { })
                .withLineageConsumer((event, metadata) -> {
                    ids.add(metadata.attributes().get("prefab-message-id"));
                    if (ids.size() == 1) {
                        throw new IllegalStateException("retry");
                    }
                });

        sqsUtil.processMessage(request, "queue-url", message("body", "1700000000000", "group-7"));
        sqsUtil.processMessage(request, "queue-url", message("body", "1700000000000", "group-7"));

        assertEquals(3, ids.size());
        assertTrue(ids.getFirst() != null && !ids.getFirst().isBlank());
        assertTrue(ids.stream().allMatch(ids.getFirst()::equals));
        verify(sqsClient, times(2)).deleteMessage(any(DeleteMessageRequest.class));
    }

    @Test
    void lineageConsumerPreservesNativeAttributesAcrossRetriesForRawDelivery() {
        var sqsClient = deletingClient();
        var body = "{\"value\":1}";
        var deserializer = notificationDeserializer();
        doReturn(new UnmappedEvent()).when(deserializer).deserialize("topic", body, UnmappedEvent.class);
        var sqsUtil = sqsUtil(sqsClient, deserializer);
        var contexts = new ArrayList<MessageLineage.Context>();
        var lineage = new MessageLineage(true);
        var request = new SqsSubscriptionRequest<>("topic", "queue", UnmappedEvent.class, event -> { })
                .withLineageConsumer((event, metadata) -> {
                    contexts.add(lineage.contextFromHeaders(metadata.attributes()));
                    if (contexts.size() == 1) {
                        throw new IllegalStateException("retry");
                    }
                });
        var message = message(body, "1700000000000", "group-7").toBuilder()
                .messageAttributes(Map.of(
                        MessageLineageHeaders.MESSAGE_ID, stringAttribute("native-id"),
                        MessageLineageHeaders.CORRELATION_IDS, stringAttribute("parent-1,parent-2")))
                .build();

        sqsUtil.processMessage(request, "queue-url", message);

        assertEquals(List.of(
                new MessageLineage.Context("native-id", List.of("parent-1", "parent-2")),
                new MessageLineage.Context("native-id", List.of("parent-1", "parent-2"))), contexts);
        verify(sqsClient).deleteMessage(any(DeleteMessageRequest.class));
    }

    @Test
    void envelopeAttributesOverrideNativeAttributesAndBinaryValuesAreIgnored() {
        var sqsClient = deletingClient();
        var body = """
                {"Message":"payload","MessageAttributes":{
                  "prefab-message-id":{"Type":"String","Value":"envelope-id"},
                  "prefab-correlation-ids":{"Type":"String","Value":"envelope-parent"},
                  "shared":{"Type":"String","Value":"envelope-value"}
                }}
                """;
        var deserializer = notificationDeserializer();
        doReturn(new UnmappedEvent()).when(deserializer).deserialize("topic", body, UnmappedEvent.class);
        var sqsUtil = sqsUtil(sqsClient, deserializer);
        var received = new ArrayList<SqsMessageMetadata>();
        var request = new SqsSubscriptionRequest<>("topic", "queue", UnmappedEvent.class, event -> { })
                .withMessageConsumer((event, metadata, acknowledgement) -> received.add(metadata));
        var message = message(body, "1700000000000", "group-7").toBuilder()
                .messageAttributes(Map.of(
                        "Prefab-Message-Id", stringAttribute("native-id"),
                        "Prefab-Correlation-Ids", stringAttribute("native-parent"),
                        "shared", stringAttribute("native-value"),
                        "native-only", stringAttribute("native-value"),
                        "number", MessageAttributeValue.builder().dataType("Number").stringValue("42").build(),
                        "binary", MessageAttributeValue.builder().dataType("Binary")
                                .binaryValue(SdkBytes.fromUtf8String("ignored")).build()))
                .build();

        sqsUtil.processMessage(request, "queue-url", message);

        var attributes = received.getFirst().attributes();
        assertEquals(Map.of(
                MessageLineageHeaders.MESSAGE_ID, "envelope-id",
                MessageLineageHeaders.CORRELATION_IDS, "envelope-parent",
                "shared", "envelope-value",
                "native-only", "native-value",
                "number", "42"), attributes);
        assertEquals(new MessageLineage.Context("envelope-id", List.of("envelope-parent")),
                new MessageLineage(true).contextFromHeaders(attributes));
    }

    @Test
    void tombstoneIsDeliveredWithoutDeserializingThePayload() {
        var sqsClient = deletingClient();
        var deserializer = deserializerFor("null", Map.of(SqsMessageMetadata.TOMBSTONE_ATTRIBUTE, "true"));
        var sqsUtil = sqsUtil(sqsClient, deserializer);
        var events = new ArrayList<UnmappedEvent>();
        var request = new SqsSubscriptionRequest<>("topic", "queue", UnmappedEvent.class, event -> {
        }).withMessageConsumer((event, metadata, acknowledgement) -> {
            events.add(event);
            assertTrue(metadata.tombstone());
            acknowledgement.acknowledge();
        });

        sqsUtil.processMessage(request, "queue-url", message("null", "1700000000000", "group-7"));

        assertEquals(1, events.size());
        assertNull(events.getFirst());
        verify(sqsClient).deleteMessage(any(DeleteMessageRequest.class));
        verify(deserializer, never()).deserialize(anyString(), anyString(), any());
    }

    @Test
    void messageStaysOnTheQueueWithoutThrowingWhenRetriesAreExhausted() {
        var sqsClient = deletingClient();
        var deserializer = deserializerFor("{\"value\":1}", Map.of());
        when(deserializer.deserialize("topic", "body", UnmappedEvent.class)).thenReturn(new UnmappedEvent());
        var sqsUtil = sqsUtil(sqsClient, deserializer);
        var request = new SqsSubscriptionRequest<>("topic", "queue", UnmappedEvent.class, event -> {
            throw new IllegalStateException("cannot be processed");
        });

        assertDoesNotThrow(() ->
                sqsUtil.processMessage(request, "queue-url", message("body", "1700000000000", "group-7")));

        assertTrue(log.messages().getLast().startsWith("Retries exhausted when processing SQS message"));
        verify(sqsClient, never()).deleteMessage(any(DeleteMessageRequest.class));
    }

    @Test
    void oversizedMessageStaysOnTheQueueWithoutRetriesAndWithoutLoggingItsBody() {
        var sqsClient = deletingClient();
        var deserializer = new SqsDeserializer(null, new EventRegistry(), EventMigrator.none(),
                JsonMapper.builder().build(), new PayloadLimit(8));
        var sqsUtil = sqsUtil(sqsClient, deserializer);
        var calls = new ArrayList<UnmappedEvent>();
        var request = new SqsSubscriptionRequest<>("topic", "queue", UnmappedEvent.class, calls::add);

        sqsUtil.processMessage(request, "queue-url", message("ada@example.com", "1700000000000", "group-7"));

        assertTrue(calls.isEmpty());
        verify(sqsClient, never()).deleteMessage(any(DeleteMessageRequest.class));
        assertThat(log.messages()).singleElement().asString()
                .contains("sqs-1", "15 bytes", "limit of 8 bytes")
                .doesNotContain("ada@example.com");
    }

    @Test
    void failureLogsNeverContainTheBody() {
        var sqsClient = deletingClient();
        var deserializer = deserializerFor("{\"value\":1}", Map.of());
        when(deserializer.deserialize("topic", "ada@example.com", UnmappedEvent.class))
                .thenReturn(new UnmappedEvent());
        var sqsUtil = sqsUtil(sqsClient, deserializer);
        var request = new SqsSubscriptionRequest<>("topic", "queue", UnmappedEvent.class, event -> {
            throw new IllegalStateException("cannot process ada@example.com");
        });

        sqsUtil.processMessage(request, "queue-url", message("ada@example.com", "1700000000000", "group-7"));

        assertThat(log.messages()).isNotEmpty().allSatisfy(line -> assertThat(line).doesNotContain("ada@example.com"));
    }

    private static SqsAsyncClient deletingClient() {
        var sqsClient = mock(SqsAsyncClient.class);
        when(sqsClient.deleteMessage(any(DeleteMessageRequest.class)))
                .thenReturn(CompletableFuture.completedFuture(DeleteMessageResponse.builder().build()));
        return sqsClient;
    }

    private static SqsDeserializer deserializerFor(String payload, Map<String, String> attributes) {
        var deserializer = mock(SqsDeserializer.class);
        when(deserializer.parseNotification(anyString()))
                .thenReturn(new SqsNotification(payload, null, attributes));
        return deserializer;
    }

    private static SqsDeserializer notificationDeserializer() {
        return spy(new SqsDeserializer(null, new EventRegistry(), EventMigrator.none(), JsonMapper.builder().build()));
    }

    private static Message message(String body, String sentTimestamp, String groupId) {
        return Message.builder()
                .messageId("sqs-1")
                .receiptHandle("receipt")
                .body(body)
                .attributes(Map.of(
                        MessageSystemAttributeName.SENT_TIMESTAMP, sentTimestamp,
                        MessageSystemAttributeName.MESSAGE_GROUP_ID, groupId))
                .build();
    }

    @Test
    void queueNameContainsApplicationName() {
        var request = new SqsSubscriptionRequest<>("topic", "order-projection-on-order-created", UnmappedEvent.class,
                event -> { });

        assertThat(sqsUtil(new EventRegistry()).queueName(request)).isEqualTo("app-order-projection-on-order-created");
    }

    @Test
    void genericQueueNameStaysWithinSqsLimitAndContainsApplication() {
        var generic = EventSubscriptionNames.name("example.Handler", "example.Changed<java.lang.String>", "topic");
        var request = new SqsSubscriptionRequest<>("topic", generic, UnmappedEvent.class, event -> { });

        assertThat(sqsUtil(new EventRegistry()).queueName(request)).hasSizeLessThanOrEqualTo(80).isNotEqualTo(generic);
    }

    private static MessageAttributeValue stringAttribute(String value) {
        return MessageAttributeValue.builder().dataType("String").stringValue(value).build();
    }

    private static SqsUtil sqsUtil(SqsAsyncClient sqsClient, SqsDeserializer deserializer) {
        return new SqsUtil("app", "", 5, 1, 1, 1.0, UNUSED_SNS_CLIENT, sqsClient, deserializer, new EventRegistry());
    }

    private static SqsUtil sqsUtil(EventRegistry eventRegistry) {
        return new SqsUtil(
                "app",
                "",
                5,
                1000,
                30000,
                1.5,
                UNUSED_SNS_CLIENT,
                UNUSED_SQS_CLIENT,
                UNUSED_SQS_DESERIALIZER,
                eventRegistry
        );
    }

    private sealed interface ParentEvent permits ChildEvent {}

    private static final class ChildEvent implements ParentEvent {}

    private static final class AmbiguousEvent {}

    private static final class UnmappedEvent {}
}
