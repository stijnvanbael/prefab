package be.appify.prefab.sns;

import be.appify.prefab.core.logging.LogCapture;
import be.appify.prefab.core.messaging.EventRegistry;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.CreateTopicRequest;
import software.amazon.awssdk.services.sns.model.CreateTopicResponse;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.CreateQueueRequest;
import software.amazon.awssdk.services.sqs.model.CreateQueueResponse;
import software.amazon.awssdk.services.sqs.model.GetQueueAttributesRequest;
import software.amazon.awssdk.services.sqs.model.GetQueueAttributesResponse;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.PurgeQueueRequest;
import software.amazon.awssdk.services.sqs.model.PurgeQueueResponse;
import software.amazon.awssdk.services.sqs.model.QueueAttributeName;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageResponse;
import software.amazon.awssdk.services.sqs.model.SetQueueAttributesRequest;
import software.amazon.awssdk.services.sqs.model.SetQueueAttributesResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link SqsUtil#interruptInFlightHandlers()} supports test isolation: interrupt the handler of a stale message,
 * report the queues to purge and keep polling, without touching production retry/dead-letter behavior.
 */
class SqsUtilResetSubscriptionsTest {

    private static final String QUEUE_URL = "http://localhost/000000000000/queue";

    private LogCapture log;

    // A poison message is handled on purpose; SqsUtil logs each failed attempt by design.
    @BeforeEach
    void captureLogs() {
        log = LogCapture.of(SqsUtil.class);
    }

    @AfterEach
    void releaseLogs() {
        log.close();
    }

    private final SqsAsyncClient sqsClient = mock(SqsAsyncClient.class);
    private final SnsClient snsClient = mock(SnsClient.class);
    private final SqsDeserializer deserializer = mock(SqsDeserializer.class);
    private final AtomicInteger deliveries = new AtomicInteger();
    private final CompletableFuture<ReceiveMessageResponse> secondPoll = new CompletableFuture<>();
    private final CountDownLatch freshDelivery = new CountDownLatch(1);
    private final CountDownLatch firstDelivery = new CountDownLatch(1);
    private SqsUtil sqsUtil;

    @AfterEach
    void tearDown() {
        sqsUtil.destroy();
    }

    @Test
    void resetInterruptsTheRetryOfAStaleMessageAndReportsTheQueue() throws Exception {
        sqsUtil = subscribeToFailingHandler();
        assertTrue(firstDelivery.await(5, TimeUnit.SECONDS));

        // The handler is now in a one minute retry back-off; reset must not wait for it.
        var queues = assertTimeoutPreemptively(Duration.ofSeconds(10), sqsUtil::interruptInFlightHandlers);

        assertEquals(java.util.List.of(QUEUE_URL), queues);
        assertEquals(1, deliveries.get());
    }

    @Test
    void resetKeepsPollingWithoutRestartingTheLongPoll() throws Exception {
        sqsUtil = subscribeToFailingHandler();
        assertTrue(firstDelivery.await(5, TimeUnit.SECONDS));

        sqsUtil.interruptInFlightHandlers();

        // The poller is never interrupted: it moves on to the next receive once the stale batch is discarded, and
        // no second poller is started that could swallow messages on an abandoned request.
        verify(sqsClient, timeout(5000).atLeast(2)).receiveMessage(any(ReceiveMessageRequest.class));
    }

    @Test
    void messageReceivedByALongPollThatWasPendingDuringTheResetIsProcessed() throws Exception {
        // The first poll returns nothing, so the poller sits in a long poll (the second receive) when the reset runs.
        sqsUtil = subscribe(ReceiveMessageResponse.builder().messages(java.util.List.<Message>of()).build());
        verify(sqsClient, timeout(5000).times(2)).receiveMessage(any(ReceiveMessageRequest.class));

        sqsUtil.interruptInFlightHandlers();
        // A new event published after the reset is delivered to the long poll that was already waiting.
        secondPoll.complete(ReceiveMessageResponse.builder().messages(
                Message.builder().messageId("fresh").receiptHandle("receipt-2").body("fresh-body").build()).build());

        assertTrue(freshDelivery.await(5, TimeUnit.SECONDS));
    }

    @Test
    void resetKeepsTheQueueAndItsTopicSubscription() {
        sqsUtil = subscribeToFailingHandler();

        sqsUtil.interruptInFlightHandlers();

        verify(sqsClient, never()).deleteQueue(any(software.amazon.awssdk.services.sqs.model.DeleteQueueRequest.class));
        verify(sqsClient, never()).purgeQueue(any(PurgeQueueRequest.class));
        verify(snsClient).subscribe(any(software.amazon.awssdk.services.sns.model.SubscribeRequest.class));
    }

    @Test
    void subscriptionsSharingAQueueReportItOnce() {
        sqsUtil = subscribeToFailingHandler();
        sqsUtil.subscribe(request());

        assertEquals(java.util.List.of(QUEUE_URL), sqsUtil.interruptInFlightHandlers());
    }

    @Test
    void closingOneOfTwoSubscriptionsOnAQueueKeepsTheQueueReported() {
        sqsUtil = subscribeToFailingHandler();
        var second = sqsUtil.subscribe(request());

        second.close();
        assertEquals(java.util.List.of(QUEUE_URL), sqsUtil.interruptInFlightHandlers());
    }

    @Test
    void destroyDuringRetryBackOffDoesNotLogAnError() throws Exception {
        var logger = (Logger) LoggerFactory.getLogger(SqsUtil.class);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            sqsUtil = subscribeToFailingHandler();
            assertTrue(firstDelivery.await(5, TimeUnit.SECONDS));

            sqsUtil.destroy();

            assertThat(appender.list).noneMatch(event -> event.getLevel().isGreaterOrEqual(Level.ERROR));
        } finally {
            logger.detachAppender(appender);
        }
    }

    private SqsUtil subscribeToFailingHandler() {
        var staleMessage = Message.builder().messageId("stale").receiptHandle("receipt").body("body").build();
        return subscribe(ReceiveMessageResponse.builder().messages(staleMessage).build());
    }

    private SqsUtil subscribe(ReceiveMessageResponse firstPoll) {
        when(snsClient.createTopic(any(CreateTopicRequest.class)))
                .thenReturn(CreateTopicResponse.builder().topicArn("arn:aws:sns:us-east-1:000000000000:topic").build());
        when(sqsClient.createQueue(any(CreateQueueRequest.class)))
                .thenReturn(CompletableFuture.completedFuture(CreateQueueResponse.builder().queueUrl(QUEUE_URL).build()));
        when(sqsClient.getQueueAttributes(any(GetQueueAttributesRequest.class)))
                .thenReturn(CompletableFuture.completedFuture(GetQueueAttributesResponse.builder()
                        .attributes(Map.of(QueueAttributeName.QUEUE_ARN, "arn:aws:sqs:us-east-1:000000000000:queue"))
                        .build()));
        when(sqsClient.setQueueAttributes(any(SetQueueAttributesRequest.class)))
                .thenReturn(CompletableFuture.completedFuture(SetQueueAttributesResponse.builder().build()));
        when(sqsClient.purgeQueue(any(PurgeQueueRequest.class)))
                .thenReturn(CompletableFuture.completedFuture(PurgeQueueResponse.builder().build()));
        // The given first poll, then a long poll the test completes, then long polls that never return.
        when(sqsClient.receiveMessage(any(ReceiveMessageRequest.class)))
                .thenReturn(CompletableFuture.completedFuture(firstPoll))
                .thenReturn(secondPoll)
                .thenAnswer(invocation -> new CompletableFuture<ReceiveMessageResponse>());
        when(deserializer.parseNotification(anyString())).thenReturn(new SqsNotification("{}", null, Map.of()));
        when(deserializer.deserialize("topic", "body", String.class)).thenReturn("stale");
        when(deserializer.deserialize("topic", "fresh-body", String.class)).thenReturn("fresh");
        var util = new SqsUtil("app", "", 5, 60_000, 60_000, 1.0, snsClient, sqsClient, deserializer,
                new EventRegistry());
        util.subscribe(request());
        return util;
    }

    private SqsSubscriptionRequest<String> request() {
        return new SqsSubscriptionRequest<>("topic", "queue", String.class, event -> {
            if (event.equals("fresh")) {
                freshDelivery.countDown();
                return;
            }
            deliveries.incrementAndGet();
            firstDelivery.countDown();
            throw new IllegalStateException("No aggregates found");
        });
    }
}
