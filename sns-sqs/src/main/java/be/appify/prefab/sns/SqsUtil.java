package be.appify.prefab.sns;

import be.appify.prefab.core.serialization.EventSubscriptionNames;
import be.appify.prefab.core.domain.EventType;
import be.appify.prefab.core.domain.MessageLineageHeaders;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.messaging.FailureSummary;
import be.appify.prefab.core.messaging.PayloadTooLargeException;
import be.appify.prefab.core.messaging.UnknownEventTypeException;
import io.awspring.cloud.sns.core.SnsTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.core.retry.RetryException;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.CreateTopicRequest;
import software.amazon.awssdk.services.sns.model.SubscribeRequest;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.CreateQueueRequest;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.GetQueueAttributesRequest;
import software.amazon.awssdk.services.sqs.model.GetQueueUrlRequest;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.MessageSystemAttributeName;
import software.amazon.awssdk.services.sqs.model.QueueAttributeName;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import software.amazon.awssdk.services.sqs.model.SetQueueAttributesRequest;
import static org.apache.commons.lang3.StringUtils.isEmpty;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Utility class for managing SNS topics, SQS queues, and for subscribing to messages with optional dead-letter handling.
 *
 * <p>Topic-to-type mappings and publish-to strategies are stored in the shared {@link EventRegistry}
 * so that a single source of truth is maintained across all messaging platforms.
 */
@Component
@ConditionalOnClass(SnsTemplate.class)
public class SqsUtil implements SqsSubscriptions, DisposableBean {
    private static final Logger log = LoggerFactory.getLogger(SqsUtil.class);
    private static final Duration WORKER_IDLE_TIMEOUT = Duration.ofSeconds(30);

    private final String applicationName;
    private final String deadLetterQueueName;
    private final Integer maxRetries;
    private final SnsClient snsClient;
    private final SqsAsyncClient sqsClient;
    private final SqsDeserializer sqsDeserializer;
    private final SqsMessageDecoder decoder;
    private final RetryTemplate retryTemplate;
    private final Set<String> sanitizedNames = ConcurrentHashMap.newKeySet();
    private final List<ActiveSubscription> activeSubscriptions = new CopyOnWriteArrayList<>();
    private final EventRegistry eventRegistry;

    /**
     * Constructs a new SqsUtil.
     *
     * @param applicationName     the Spring application name
     * @param deadLetterQueueName the dead-letter queue name (optional)
     * @param maxRetries          the maximum number of receive attempts before routing to the DLQ
     * @param minimumBackoff      the minimum backoff time in milliseconds
     * @param maximumBackoff      the maximum backoff time in milliseconds
     * @param backoffMultiplier   the backoff multiplier
     * @param snsClient           the SNS sync client
     * @param sqsClient           the SQS async client
     * @param sqsDeserializer     the SQS deserializer
     * @param eventRegistry       the shared event registry
     */
    public SqsUtil(
            @Value("${spring.application.name}") String applicationName,
            @Value("${prefab.dlt.topic.name:}") String deadLetterQueueName,
            @Value("${prefab.dlt.retries.limit:5}") Integer maxRetries,
            @Value("${prefab.dlt.retries.minimum-backoff-ms:1000}") Integer minimumBackoff,
            @Value("${prefab.dlt.retries.maximum-backoff-ms:30000}") Integer maximumBackoff,
            @Value("${prefab.dlt.retries.backoff-multiplier:1.5}") Double backoffMultiplier,
            SnsClient snsClient,
            SqsAsyncClient sqsClient,
            SqsDeserializer sqsDeserializer,
            EventRegistry eventRegistry
    ) {
        this.applicationName = applicationName;
        this.deadLetterQueueName = !isEmpty(deadLetterQueueName) ? deadLetterQueueName : applicationName + ".dlt";
        this.maxRetries = maxRetries;
        this.snsClient = snsClient;
        this.sqsClient = sqsClient;
        this.sqsDeserializer = sqsDeserializer;
        this.decoder = new SqsMessageDecoder(sqsDeserializer);
        this.eventRegistry = eventRegistry;
        this.retryTemplate = new RetryTemplate(org.springframework.core.retry.RetryPolicy.builder()
                .maxRetries(maxRetries)
                .delay(java.time.Duration.ofMillis(minimumBackoff))
                .maxDelay(java.time.Duration.ofMillis(maximumBackoff))
                .multiplier(backoffMultiplier)
                .build());
    }

    RetryTemplate retryTemplate() {
        return retryTemplate;
    }

    String deadLetterQueueName() {
        return deadLetterQueueName;
    }

    /**
     * Ensures that the specified SNS topic exists, creating it if necessary.
     *
     * @param topicName
     *         the topic name
     * @return the topic ARN
     */
    public String ensureTopicExists(String topicName) {
        return ensureTopicExists(topicName, topicName.endsWith(".fifo"));
    }

    /**
     * Ensures that the specified SNS topic exists, creating a FIFO topic when requested.
     *
     * @param topicName topic name, optionally ending in {@code .fifo}
     * @param fifo whether the topic should use FIFO delivery
     * @return the topic ARN
     */
    public String ensureTopicExists(String topicName, boolean fifo) {
        var fifoTopic = fifo || topicName.endsWith(".fifo");
        var effectiveTopicName = sanitized(fifoTopic ? withFifoSuffix(topicName) : topicName, fifoTopic, "SNS topic");
        try {
            var request = CreateTopicRequest.builder().name(effectiveTopicName);
            if (fifoTopic) {
                request.attributes(Map.of("FifoTopic", "true", "ContentBasedDeduplication", "false"));
            }
            var createResponse = snsClient.createTopic(request.build());
            return createResponse.topicArn();
        } catch (Exception e) {
            throw new IllegalStateException(
                    "Failed to create SNS topic [%s], make sure SNS is available".formatted(effectiveTopicName), e);
        }
    }

    /**
     * Subscribes to an SNS topic via an SQS queue, creating the queue if necessary.
     *
     * @param request
     *         the subscription request containing queue name, topic, type, and consumer
     * @param <T>
     *         the type of the messages
     * @return a handle that stops polling the queue; the queue and its subscription to the topic are kept
     */
    @Override
    public <T> SqsSubscription subscribe(SqsSubscriptionRequest<T> request) {
        var fifo = isFifoSubscription(request);
        var topicArn = ensureTopicExists(request.topic(), fifo);
        var queueUrl = ensureQueueExists(queueName(request), fifo);
        var queueArn = getQueueArn(queueUrl);
        request.visibilityTimeout().ifPresent(timeout -> setVisibilityTimeout(queueUrl, timeout));

        if (request.isUsingDefaultDeadLetterQueueName()) {
            configureDlq(queueUrl, deadLetterQueueName, maxRetries, fifo);
        } else if (request.deadLetterQueueName() != null) {
            configureDlq(queueUrl, request.deadLetterQueueName(), maxRetries, fifo);
        }

        subscribeQueueToTopic(topicArn, queueArn);
        return startPolling(request, queueUrl);
    }

    /**
     * Resolves the topics to which the given event should be dispatched, applying the registered
     * {@link be.appify.prefab.core.annotations.PublishTo} strategy. Delegates to the shared {@link EventRegistry}.
     *
     * @param event the event instance
     * @return the ordered list of target topic names
     * @throws IllegalArgumentException if no topics are registered for the event type
     */
    public List<String> topicsForDispatch(Object event) {
        return eventRegistry.topicsForDispatch(event);
    }

    /**
     * Resolves the SNS topic for a given event type.
     *
     * @param type the event class
     * @return the registered topic name
     * @throws IllegalArgumentException if no topic is registered for the type
     * @throws IllegalStateException    if multiple topics are registered for the type
     */
    public String topicForType(Class<?> type) {
        return eventRegistry.topicForType(type);
    }

    /**
     * Resolves the SNS topic for a given event type if exactly one is registered.
     *
     * @param type the event class
     * @return the registered topic name if found
     * @throws IllegalStateException if multiple topics are registered for the type
     */
    public Optional<String> tryTopicForType(Class<?> type) {
        return eventRegistry.tryTopicForType(type);
    }

    /**
     * Checks registration without requiring the event to have exactly one topic.
     *
     * @param type event class
     * @return whether any binding of the event is registered
     */
    public boolean hasTopicForType(Class<?> type) {
        return eventRegistry.hasTopicForType(type);
    }

    /**
     * Checks whether a concrete binding is registered.
     *
     * @param type concrete event binding
     * @return whether the binding has registered topics
     */
    public boolean hasTopicForType(EventType<?> type) {
        return !eventRegistry.topicsForType(type).isEmpty();
    }

    /**
     * Checks whether a partitioning key is registered for the event.
     *
     * @param event event instance
     * @return whether the event is configured for FIFO delivery
     */
    public boolean hasPartitioningKey(Object event) {
        return eventRegistry.hasPartitioningKey(event);
    }

    /**
     * Returns the partitioning key for the given event, when one is registered.
     *
     * @param event event instance
     * @return the partitioning key, or empty when no key extractor is registered
     */
    public Optional<String> keyFor(Object event) {
        return eventRegistry.keyFor(event);
    }

    /**
     * The name of the SQS queue a request is served by: the request's name qualified with the application name.
     *
     * @param request subscription request
     * @return the queue name in the AWS account
     */
    String queueName(SqsSubscriptionRequest<?> request) {
        return EventSubscriptionNames.qualify(applicationName, request.queueName());
    }

    private String ensureQueueExists(String queueName, boolean fifo) {
        var fifoQueue = fifo || queueName.endsWith(".fifo");
        var sanitizedName = sanitized(fifoQueue ? withFifoSuffix(queueName) : queueName, fifoQueue, "SQS queue");
        try {
            var request = CreateQueueRequest.builder().queueName(sanitizedName);
            if (fifoQueue) {
                request.attributes(Map.of(QueueAttributeName.FIFO_QUEUE, "true"));
            }
            return sqsClient.createQueue(request.build()).get().queueUrl();
        } catch (Exception e) {
            try {
                return sqsClient.getQueueUrl(
                        GetQueueUrlRequest.builder().queueName(sanitizedName).build()
                ).get().queueUrl();
            } catch (Exception ex) {
                throw new IllegalStateException(
                        "Failed to create or get SQS queue [%s]".formatted(sanitizedName), ex);
            }
        }
    }

    private String getQueueArn(String queueUrl) {
        try {
            var attributes = sqsClient.getQueueAttributes(
                    GetQueueAttributesRequest.builder()
                            .queueUrl(queueUrl)
                            .attributeNames(QueueAttributeName.QUEUE_ARN)
                            .build()
            ).get().attributes();
            return attributes.get(QueueAttributeName.QUEUE_ARN);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to get queue ARN for [%s]".formatted(queueUrl), e);
        }
    }

    private void configureDlq(String queueUrl, String dlqName, Integer maxReceiveCount, boolean fifo) {
        var dlqUrl = ensureQueueExists(dlqName, fifo);
        var dlqArn = getQueueArn(dlqUrl);
        var redrivePolicy = "{\"maxReceiveCount\":%d,\"deadLetterTargetArn\":\"%s\"}"
                .formatted(maxReceiveCount, dlqArn);
        try {
            sqsClient.setQueueAttributes(
                    SetQueueAttributesRequest.builder()
                            .queueUrl(queueUrl)
                            .attributes(Map.of(QueueAttributeName.REDRIVE_POLICY, redrivePolicy))
                            .build()
            ).get();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to configure DLQ for queue [%s]".formatted(queueUrl), e);
        }
    }

    private void setVisibilityTimeout(String queueUrl, Duration timeout) {
        try {
            sqsClient.setQueueAttributes(
                    SetQueueAttributesRequest.builder()
                            .queueUrl(queueUrl)
                            .attributes(Map.of(QueueAttributeName.VISIBILITY_TIMEOUT,
                                    Long.toString(Math.max(1, timeout.toSeconds()))))
                            .build()
            ).get();
        } catch (Exception e) {
            throw new IllegalStateException(
                    "Failed to set the visibility timeout of queue [%s]".formatted(queueUrl), e);
        }
    }

    private boolean isFifoSubscription(SqsSubscriptionRequest<?> request) {
        return request.fifo()
                || request.topic().endsWith(".fifo")
                || request.eventType()
                        .map(eventRegistry::hasPartitioningKey)
                        .orElseGet(() -> eventRegistry.hasPartitioningKey(request.type()));
    }

    /**
     * SNS topics and SQS queues only allow letters, digits, hyphens and underscores (and the {@code .fifo} suffix of
     * FIFO ones), while event topics such as {@code shop.order} commonly contain dots. Producers and consumers both
     * resolve their resource through here, so they end up on the same name.
     */
    private String sanitized(String name, boolean fifo, String resource) {
        var stem = fifo ? name.substring(0, name.length() - ".fifo".length()) : name;
        var sanitizedName = stem.replaceAll("[^a-zA-Z0-9_-]", "-") + (fifo ? ".fifo" : "");
        if (!sanitizedName.equals(name) && sanitizedNames.add(name)) {
            // Dots are Prefab's own naming convention and the mapping is stable for existing deployments, so this is
            // a diagnostic, not something a user can act on. Logged once per name.
            log.debug("{} name [{}] contains characters that SNS and SQS do not allow and was sanitized to [{}]",
                    resource, name, sanitizedName);
        }
        return sanitizedName;
    }

    private static String withFifoSuffix(String name) {
        return name.endsWith(".fifo") ? name : name + ".fifo";
    }

    private void subscribeQueueToTopic(String topicArn, String queueArn) {
        try {
            snsClient.subscribe(
                    SubscribeRequest.builder()
                            .topicArn(topicArn)
                            .protocol("sqs")
                            .endpoint(queueArn)
                            .build()
            );
        } catch (Exception e) {
            throw new IllegalStateException(
                    "Failed to subscribe queue [%s] to topic [%s]".formatted(queueArn, topicArn), e);
        }
    }

    private <T> SqsSubscription startPolling(SqsSubscriptionRequest<T> request, String queueUrl) {
        var active = new ActiveSubscription(
                request, queueUrl, daemonExecutor("sqs-poller-" + request.queueName()),
                daemonExecutor("sqs-worker-" + request.queueName()), new AtomicLong(), new AtomicReference<>());
        active.poller().submit(() -> poll(active));
        activeSubscriptions.add(active);
        return () -> {
            activeSubscriptions.remove(active);
            stop(active);
        };
    }

    private static ExecutorService daemonExecutor(String threadName) {
        return Executors.newSingleThreadExecutor(r -> {
            var thread = new Thread(r, threadName);
            thread.setDaemon(true);
            return thread;
        });
    }

    private <T> void poll(ActiveSubscription active) {
        @SuppressWarnings("unchecked")
        var request = (SqsSubscriptionRequest<T>) active.request();
        while (!Thread.currentThread().isInterrupted() && !active.poller().isShutdown()) {
            try {
                var messages = sqsClient.receiveMessage(
                        ReceiveMessageRequest.builder()
                                .queueUrl(active.queueUrl())
                                .maxNumberOfMessages(10)
                                .waitTimeSeconds(20)
                                .messageAttributeNames("All")
                                .messageSystemAttributeNames(MessageSystemAttributeName.ALL)
                                .build()
                ).get().messages();
                // Read after the long poll returns: a reset may happen while it is waiting, and a message that
                // arrives afterwards is valid. Only messages that were received before a reset are stale.
                var generation = active.generation().get();
                for (var message : messages) {
                    if (active.generation().get() != generation) {
                        // A reset purged the queue: the rest of this batch is stale.
                        break;
                    }
                    processCancellable(active, request, message, generation);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                logPollFailure(active, request, e);
            }
        }
    }

    private void logPollFailure(ActiveSubscription active, SqsSubscriptionRequest<?> request, Exception failure) {
        if (active.poller().isShutdown()) {
            // The poller is shut down while a long poll is pending; the client reports that as an abort.
            log.debug("Stopped polling SQS queue [{}]", request.queueName(), failure);
        } else {
            log.error("Error polling SQS queue [{}]", request.queueName(), failure);
        }
    }

    /**
     * Handles the message on a worker thread of its own, so that a reset can interrupt a handler that is stuck in its
     * retry back-off without interrupting the polling thread. Interrupting a pending long poll does not cancel it on
     * the broker: the abandoned request would still receive the next message and hide it until its visibility
     * timeout expires.
     */
    private <T> void processCancellable(
            ActiveSubscription active, SqsSubscriptionRequest<T> request, Message message, long generation
    ) throws InterruptedException {
        var task = active.worker().submit(() -> processMessage(request, active.queueUrl(), message));
        active.inFlight().set(task);
        if (active.generation().get() != generation) {
            task.cancel(true);
        }
        try {
            task.get();
        } catch (CancellationException e) {
            log.debug("Discarded SQS message [{}] of queue [{}] because the subscription was reset",
                    message.messageId(), request.queueName());
        } catch (ExecutionException e) {
            log.error("Error processing SQS message [{}] of queue [{}]: {}",
                    message.messageId(), request.queueName(), FailureSummary.of(e));
        } finally {
            active.inFlight().set(null);
        }
    }

    private void stop(ActiveSubscription active) {
        active.poller().shutdownNow();
        active.worker().shutdownNow();
        awaitTermination(active.poller());
        awaitTermination(active.worker());
    }

    private void awaitTermination(ExecutorService executor) {
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                log.warn("An SQS executor did not terminate within 5 seconds");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Interrupts the handler of every subscription that is processing a message, waits until each is done, and makes
     * the polling threads discard the batch they are working on. Polling is never stopped and no queue is touched.
     * <p>
     * Tests clean their persistence before each test, while queues keep messages published by earlier tests. Such a
     * stale message targets rows that no longer exist, so its handler fails and is retried inline on the queue's
     * single worker, starving the valid events that follow. The caller purges the returned queues to drop the
     * messages that were not processed yet, as the test isolation of {@code prefab-test} does. Production processing
     * semantics (retry, redelivery, dead-letter) are unchanged.
     *
     * @return the URLs of the queues of the active subscriptions, without duplicates
     */
    public List<String> interruptInFlightHandlers() {
        var snapshot = List.copyOf(activeSubscriptions);
        snapshot.forEach(active -> active.generation().incrementAndGet());
        snapshot.forEach(this::interruptInFlight);
        return snapshot.stream().map(ActiveSubscription::queueUrl).distinct().toList();
    }

    private void interruptInFlight(ActiveSubscription active) {
        Optional.ofNullable(active.inFlight().get()).ifPresent(task -> task.cancel(true));
        try {
            // The worker is single-threaded: once this no-op runs, the interrupted handler has returned.
            active.worker().submit(() -> { }).get(WORKER_IDLE_TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.warn("SQS worker for queue [{}] did not become idle: {}", active.request().queueName(), e.getMessage());
        }
    }

    /** A running subscription, retained so test isolation can interrupt its handler and find its queue. */
    private record ActiveSubscription(
            SqsSubscriptionRequest<?> request,
            String queueUrl,
            ExecutorService poller,
            ExecutorService worker,
            AtomicLong generation,
            AtomicReference<Future<?>> inFlight) {}

    <T> void processMessage(SqsSubscriptionRequest<T> request, String queueUrl, Message message) {
        if (rejectedAsTooLarge(request, message)) {
            return;
        }
        var metadata = request.messageConsumer().isPresent() || request.lineageConsumer().isPresent()
                ? Optional.of(metadataOf(message)) : Optional.<SqsMessageMetadata>empty();
        if (request.lineageConsumer().isPresent()) {
            metadata = metadata.map(value -> new SqsMessageMetadata(value.messageId(),
                    MessageLineageHeaders.withMessageId(value.attributes(), "sqs", value.messageId()),
                    value.sentTimestamp(), value.messageGroupId()));
        }
        var tombstone = request.messageConsumer().isPresent()
                && metadata.filter(SqsMessageMetadata::tombstone).isPresent();
        Optional<T> decoded;
        try {
            decoded = tombstone ? Optional.empty() : decoder.decode(request, message.body());
        } catch (UnknownEventTypeException e) {
            log.warn("Ignoring SQS message with unknown event type [{}] on topic [{}]",
                    e.eventTypeName(), request.topic());
            deleteMessage(queueUrl, message);
            return;
        }
        if (!tombstone && decoded.isEmpty()) {
            log.debug("Skipping SQS message for another concrete binding on topic [{}]", request.topic());
            deleteMessage(queueUrl, message);
            return;
        }
        // A tombstone carries no payload: message consumers receive null together with its metadata.
        var event = decoded.orElse(null);
        var deliveryMetadata = metadata;
        try {
            request.retryTemplate().orElse(retryTemplate).execute(() -> {
                try {
                    if (request.messageConsumer().isPresent()) {
                        request.messageConsumer().orElseThrow()
                                .accept(event, deliveryMetadata.orElseThrow(), () -> deleteMessage(queueUrl, message));
                    } else {
                        if (request.lineageConsumer().isPresent()) {
                            request.lineageConsumer().orElseThrow().accept(event, deliveryMetadata.orElseThrow());
                        } else {
                            request.consumer().accept(event);
                        }
                        deleteMessage(queueUrl, message);
                    }
                } catch (Exception e) {
                    // The body and the messages of decoding failures are not logged: they can contain personal data.
                    log.warn("Error processing SQS message [{}] of queue [{}]: {}",
                            message.messageId(), request.queueName(), FailureSummary.of(e));
                    throw e;
                }
                return null;
            });
        } catch (RetryException e) {
            // RetryTemplate keeps the thread's interrupt flag when it aborts a back-off, and its exception only carries
            // the failure of the last attempt, so the flag is the only sign of an interruption.
            if (Thread.currentThread().isInterrupted()) {
                // The subscription is stopping or was reset: the message stays on the queue and is redelivered.
                log.debug("Stopped retrying SQS message [{}] because the subscription was interrupted",
                        message.messageId(), e);
                return;
            }
            // Not rethrown: the message stays on the queue and SQS redelivers it or routes it to the dead-letter
            // queue once its visibility timeout expires. Rethrowing would only skip the rest of the polled batch.
            log.error("Retries exhausted when processing SQS message [{}] of queue [{}]: {}",
                    message.messageId(), request.queueName(), FailureSummary.of(e));
        }
    }

    /**
     * Leaves a message that is larger than the limit on the queue, before it is read: retrying cannot make it
     * smaller, so it skips the retry policy and SQS moves it to the dead-letter queue once it was received the
     * configured number of times. Only the size is logged, never the body.
     */
    private boolean rejectedAsTooLarge(SqsSubscriptionRequest<?> request, Message message) {
        try {
            sqsDeserializer.requireWithinLimit(message.body());
            return false;
        } catch (PayloadTooLargeException e) {
            log.error("Rejecting SQS message [{}] of queue [{}]: {}",
                    message.messageId(), request.queueName(), e.getMessage());
            return true;
        }
    }

    private SqsMessageMetadata metadataOf(Message message) {
        var systemAttributes = message.attributes();
        var sentTimestamp = Optional.ofNullable(systemAttributes.get(MessageSystemAttributeName.SENT_TIMESTAMP))
                .map(millis -> Instant.ofEpochMilli(Long.parseLong(millis)))
                .orElseGet(Instant::now);
        var groupId = Optional.ofNullable(systemAttributes.get(MessageSystemAttributeName.MESSAGE_GROUP_ID));
        var attributes = new HashMap<String, String>();
        message.messageAttributes().forEach((name, value) -> {
            if (value.stringValue() != null) {
                attributes.put(name, value.stringValue());
            }
        });
        var envelopeAttributes = sqsDeserializer.parseNotification(message.body()).attributes();
        // The SNS envelope wins over native attributes, including case variants of lineage headers.
        envelopeAttributes.keySet().stream()
                .filter(name -> MessageLineageHeaders.MESSAGE_ID.equalsIgnoreCase(name)
                        || MessageLineageHeaders.CORRELATION_IDS.equalsIgnoreCase(name))
                .forEach(name -> attributes.keySet().removeIf(name::equalsIgnoreCase));
        attributes.putAll(envelopeAttributes);
        return new SqsMessageMetadata(
                message.messageId(),
                attributes,
                sentTimestamp,
                groupId);
    }

    private void deleteMessage(String queueUrl, Message message) {
        try {
            sqsClient.deleteMessage(
                    DeleteMessageRequest.builder()
                            .queueUrl(queueUrl)
                            .receiptHandle(message.receiptHandle())
                            .build()
            ).get();
        } catch (Exception e) {
            log.warn("Failed to delete SQS message: {}", message.messageId(), e);
        }
    }

    /**
     * Shuts down all SQS polling executors, stopping message consumption.
     */
    @Override
    public void destroy() {
        activeSubscriptions.forEach(this::stop);
    }
}
