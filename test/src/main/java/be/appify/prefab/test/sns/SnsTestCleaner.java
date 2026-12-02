package be.appify.prefab.test.sns;

import be.appify.prefab.core.sns.SqsUtil;
import java.util.concurrent.ExecutionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.DeleteTopicRequest;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.DeleteQueueRequest;
import software.amazon.awssdk.services.sqs.model.PurgeQueueRequest;

/**
 * Removes SNS/SQS infrastructure for test isolation.
 * <p>
 * These operations delete topics and queues in bulk. They live in {@code prefab-test} rather than on the production
 * {@link SqsUtil}, so that no application bean can wipe real infrastructure by mistake.
 */
@Component
@ConditionalOnBean(SqsUtil.class)
public class SnsTestCleaner {
    private static final Logger log = LoggerFactory.getLogger(SnsTestCleaner.class);
    private final SqsUtil sqsUtil;
    private final SqsAsyncClient sqsClient;
    private final SnsClient snsClient;

    /**
     * Constructs a new SnsTestCleaner.
     *
     * @param sqsUtil   the SQS utility whose subscriptions are managed
     * @param sqsClient the SQS client used to purge and delete queues
     * @param snsClient the SNS client used to delete topics
     */
    public SnsTestCleaner(SqsUtil sqsUtil, SqsAsyncClient sqsClient, SnsClient snsClient) {
        this.sqsUtil = sqsUtil;
        this.sqsClient = sqsClient;
        this.snsClient = snsClient;
    }

    /**
     * Gives every subscription a clean slate: interrupts the handlers that are processing a message, waits until
     * they are done and purges every subscribed queue. Polling is never stopped.
     * <p>
     * Tests clean their persistence before each test, while queues keep messages published by earlier tests. Such a
     * stale message targets rows that no longer exist, so its handler fails and is retried inline on the queue's
     * single worker, starving the valid events that follow. Production processing semantics (retry, redelivery,
     * dead-letter) are unchanged; this only drops messages that were not processed yet.
     */
    public void resetSubscriptions() {
        sqsUtil.interruptInFlightHandlers().forEach(this::purgeQuietly);
    }

    /** Deletes all SQS queues. */
    public void deleteAllQueues() {
        try {
            for (var url : sqsClient.listQueues().get().queueUrls()) {
                sqsClient.deleteQueue(DeleteQueueRequest.builder().queueUrl(url).build()).get();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | RuntimeException e) {
            log.warn("Failed to delete all SQS queues", e);
        }
    }

    /** Deletes all SNS topics. */
    public void deleteAllTopics() {
        try {
            for (var topic : snsClient.listTopics().topics()) {
                snsClient.deleteTopic(DeleteTopicRequest.builder().topicArn(topic.topicArn()).build());
            }
        } catch (RuntimeException e) {
            log.warn("Failed to delete all SNS topics", e);
        }
    }

    private void purgeQuietly(String queueUrl) {
        try {
            sqsClient.purgeQueue(PurgeQueueRequest.builder().queueUrl(queueUrl).build()).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | RuntimeException e) {
            log.warn("Could not purge SQS queue [{}]: {}", queueUrl, e.getMessage(), e);
        }
    }
}
