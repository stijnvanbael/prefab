package be.appify.prefab.test.sns;

import be.appify.prefab.core.sns.SqsUtil;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.DeleteTopicRequest;
import software.amazon.awssdk.services.sns.model.ListTopicsResponse;
import software.amazon.awssdk.services.sns.model.Topic;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.DeleteQueueRequest;
import software.amazon.awssdk.services.sqs.model.DeleteQueueResponse;
import software.amazon.awssdk.services.sqs.model.ListQueuesResponse;
import software.amazon.awssdk.services.sqs.model.PurgeQueueRequest;
import software.amazon.awssdk.services.sqs.model.PurgeQueueResponse;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SnsTestCleanerTest {
    private final SqsUtil sqsUtil = mock(SqsUtil.class);
    private final SqsAsyncClient sqsClient = mock(SqsAsyncClient.class);
    private final SnsClient snsClient = mock(SnsClient.class);
    private final SnsTestCleaner cleaner = new SnsTestCleaner(sqsUtil, sqsClient, snsClient);

    @Test
    void resetPurgesEveryQueueOfAnActiveSubscriptionAndNothingElse() {
        when(sqsUtil.interruptInFlightHandlers()).thenReturn(List.of("http://sqs/one", "http://sqs/two"));
        when(sqsClient.purgeQueue(any(PurgeQueueRequest.class)))
                .thenReturn(CompletableFuture.completedFuture(PurgeQueueResponse.builder().build()));

        cleaner.resetSubscriptions();

        verify(sqsClient).purgeQueue(argThat((PurgeQueueRequest request) -> request.queueUrl().equals("http://sqs/one")));
        verify(sqsClient).purgeQueue(argThat((PurgeQueueRequest request) -> request.queueUrl().equals("http://sqs/two")));
        verify(sqsClient, never()).deleteQueue(any(DeleteQueueRequest.class));
    }

    @Test
    void resetPurgesTheRemainingQueuesWhenOneFails() {
        when(sqsUtil.interruptInFlightHandlers()).thenReturn(List.of("http://sqs/one", "http://sqs/two"));
        when(sqsClient.purgeQueue(any(PurgeQueueRequest.class))).thenAnswer(invocation ->
                invocation.<PurgeQueueRequest>getArgument(0).queueUrl().equals("http://sqs/one")
                        ? CompletableFuture.failedFuture(new IllegalStateException("purge in progress"))
                        : CompletableFuture.completedFuture(PurgeQueueResponse.builder().build()));

        cleaner.resetSubscriptions();

        verify(sqsClient).purgeQueue(argThat((PurgeQueueRequest request) -> request.queueUrl().equals("http://sqs/two")));
    }

    @Test
    void deleteAllQueuesRemovesEveryQueue() {
        when(sqsClient.listQueues()).thenReturn(CompletableFuture.completedFuture(
                ListQueuesResponse.builder().queueUrls("http://sqs/one", "http://sqs/two").build()));
        when(sqsClient.deleteQueue(any(DeleteQueueRequest.class)))
                .thenReturn(CompletableFuture.completedFuture(DeleteQueueResponse.builder().build()));

        cleaner.deleteAllQueues();

        verify(sqsClient).deleteQueue(argThat((DeleteQueueRequest request) -> request.queueUrl().equals("http://sqs/one")));
        verify(sqsClient).deleteQueue(argThat((DeleteQueueRequest request) -> request.queueUrl().equals("http://sqs/two")));
    }

    @Test
    void deleteAllTopicsRemovesEveryTopic() {
        when(snsClient.listTopics()).thenReturn(ListTopicsResponse.builder()
                .topics(Topic.builder().topicArn("arn:one").build(), Topic.builder().topicArn("arn:two").build())
                .build());

        cleaner.deleteAllTopics();

        verify(snsClient).deleteTopic(argThat((DeleteTopicRequest request) -> request.topicArn().equals("arn:one")));
        verify(snsClient).deleteTopic(argThat((DeleteTopicRequest request) -> request.topicArn().equals("arn:two")));
    }
}
