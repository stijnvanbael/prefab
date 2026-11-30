package be.appify.prefab.core.sns;

import be.appify.prefab.core.kafka.EventRegistry;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.CreateTopicRequest;
import software.amazon.awssdk.services.sns.model.CreateTopicResponse;
import software.amazon.awssdk.services.sns.model.SubscribeRequest;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.CreateQueueRequest;
import software.amazon.awssdk.services.sqs.model.CreateQueueResponse;
import software.amazon.awssdk.services.sqs.model.GetQueueAttributesRequest;
import software.amazon.awssdk.services.sqs.model.GetQueueAttributesResponse;
import software.amazon.awssdk.services.sqs.model.PurgeQueueRequest;
import software.amazon.awssdk.services.sqs.model.PurgeQueueResponse;
import software.amazon.awssdk.services.sqs.model.QueueAttributeName;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageResponse;
import software.amazon.awssdk.services.sqs.model.SetQueueAttributesRequest;
import software.amazon.awssdk.services.sqs.model.SetQueueAttributesResponse;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link SqsUtil#resetSubscriptions()} isolates tests: stop polling, purge the queues and resume polling, without
 * touching production retry/dead-letter behavior.
 */
class SqsUtilResetSubscriptionsTest {
    private static final String QUEUE_URL = "http://localhost/000000000000/queue";

    private final SqsAsyncClient sqsClient = mock(SqsAsyncClient.class);
    private final SnsClient snsClient = mock(SnsClient.class);
    private SqsUtil sqsUtil;

    @AfterEach
    void tearDown() {
        sqsUtil.destroy();
    }

    @Test
    void resetPurgesTheQueueAndResumesPolling() {
        sqsUtil = subscribedUtil();
        verify(sqsClient, timeout(2000)).receiveMessage(any(ReceiveMessageRequest.class));

        sqsUtil.resetSubscriptions();

        verify(sqsClient).purgeQueue(argThat((PurgeQueueRequest request) -> request.queueUrl().equals(QUEUE_URL)));
        // the first poller was blocked in a long poll; a second receive proves polling was resumed
        verify(sqsClient, timeout(2000).atLeast(2)).receiveMessage(any(ReceiveMessageRequest.class));
    }

    @Test
    void resetKeepsTheQueueAndItsTopicSubscription() {
        sqsUtil = subscribedUtil();

        sqsUtil.resetSubscriptions();

        verify(sqsClient, never()).deleteQueue(any(software.amazon.awssdk.services.sqs.model.DeleteQueueRequest.class));
        verify(snsClient).subscribe(any(SubscribeRequest.class));
    }

    @Test
    void closedSubscriptionIsNotRestartedByReset() {
        sqsUtil = subscribedUtil();
        var subscription = sqsUtil.subscribe(request());
        subscription.close();

        sqsUtil.resetSubscriptions();

        // only the still-active subscription is purged and restarted
        verify(sqsClient, times(1)).purgeQueue(any(PurgeQueueRequest.class));
    }

    private SqsUtil subscribedUtil() {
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
        // A long poll that never returns, as on an empty queue: only an interrupt ends it.
        when(sqsClient.receiveMessage(any(ReceiveMessageRequest.class)))
                .thenAnswer(invocation -> new CompletableFuture<ReceiveMessageResponse>());
        var util = new SqsUtil("app", "", 5, 1, 1, 1.0, snsClient, sqsClient, mock(SqsDeserializer.class),
                new EventRegistry());
        util.subscribe(request());
        return util;
    }

    private static SqsSubscriptionRequest<String> request() {
        return new SqsSubscriptionRequest<>("topic", "queue", String.class, event -> { });
    }
}
