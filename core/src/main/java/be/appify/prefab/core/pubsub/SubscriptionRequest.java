package be.appify.prefab.core.pubsub;

import be.appify.prefab.core.annotations.EventHandlerConfig;
import be.appify.prefab.core.api.GeneratedCodeSupport;
import be.appify.prefab.core.domain.EventType;
import com.google.pubsub.v1.DeadLetterPolicy;
import com.google.pubsub.v1.PubsubMessage;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.BiConsumer;
import org.springframework.core.retry.RetryTemplate;

/**
 * Request to subscribe to a Pub/Sub topic.
 *
 * @param <T>
 *         The type of the event to subscribe to.
 */
@GeneratedCodeSupport
public class SubscriptionRequest<T> {
    /** The default dead letter policy to use if none is provided. */
    public static final DeadLetterPolicy DEFAULT_DEAD_LETTER_POLICY = DeadLetterPolicy.newBuilder()
            .setDeadLetterTopic(EventHandlerConfig.DEFAULT_DEAD_LETTER_TOPIC)
            .build();
    private final String topic;
    private final String subscription;
    private final Class<T> type;
    private final Consumer<T> consumer;
    private final Optional<EventType<T>> eventType;
    private Consumer<PubsubMessage> rawConsumer;
    private BiConsumer<T, Map<String, String>> messageConsumer;
    private RetryTemplate retryTemplate = null;
    private Executor executor = Runnable::run;
    private DeadLetterPolicy deadLetterPolicy = DEFAULT_DEAD_LETTER_POLICY;

    /**
     * Creates a new subscribe request.
     *
     * @param topic
     *         The topic to subscribe to.
     * @param subscription
     *         The subscription name.
     * @param type
     *         The type of the event to subscribe to.
     * @param consumer
     *         The consumer to handle the events.
     */
    public SubscriptionRequest(
            String topic,
            String subscription,
            Class<T> type,
            Consumer<T> consumer
    ) {
        this.topic = topic;
        this.subscription = subscription;
        this.type = type;
        this.consumer = consumer;
        this.eventType = Optional.empty();
    }

    /**
     * Creates a request for one concrete generic event binding.
     *
     * @param topic source topic
     * @param subscription independent subscription name
     * @param type concrete event token
     * @param consumer event consumer
     */
    @SuppressWarnings("unchecked")
    public SubscriptionRequest(String topic, String subscription, EventType<T> type, Consumer<T> consumer) {
        this.topic = topic;
        this.subscription = subscription;
        this.type = (Class<T>) type.rawType();
        this.consumer = consumer;
        this.eventType = Optional.of(type);
    }

    /** @return the concrete binding, empty for legacy class-based subscriptions */
    public Optional<EventType<T>> eventType() {
        return eventType;
    }

    /**
     * Creates a request whose consumer receives the complete Pub/Sub message. The consumer must return only after
     * processing has committed; failures are handled by the normal retry and dead-letter policy.
     *
     * @param topic source topic
     * @param subscription independent subscription name
     * @param consumer consumer of the message and its metadata
     * @return the request
     */
    public static SubscriptionRequest<PubsubMessage> raw(
            String topic, String subscription, Consumer<PubsubMessage> consumer
    ) {
        var request = new SubscriptionRequest<>(topic, subscription, PubsubMessage.class, consumer);
        request.rawConsumer = consumer;
        return request;
    }

    /** @return the metadata-aware consumer, if this is a raw request */
    public Optional<Consumer<PubsubMessage>> rawConsumer() {
        return Optional.ofNullable(rawConsumer);
    }

    /**
     * Gets the topic to subscribe to.
     *
     * @return The topic.
     */
    public String topic() {
        return topic;
    }

    /**
     * Gets the subscription name.
     *
     * @return The subscription name.
     */
    public String subscription() {
        return subscription;
    }

    /**
     * Gets the type of the event to subscribe to.
     *
     * @return The event type.
     */
    public Class<T> type() {
        return type;
    }

    /**
     * Gets the consumer to handle the events.
     *
     * @return The consumer.
     */
    public Consumer<T> consumer() {
        return consumer;
    }

    /**
     * Gets the executor to run the consumer.
     *
     * @return The executor.
     */
    public Executor executor() {
        return executor;
    }

    /**
     * Gets the retry template for handling retries.
     *
     * @return An optional retry template.
     */
    public Optional<RetryTemplate> retryTemplate() {
        return Optional.ofNullable(retryTemplate);
    }

    /**
     * Sets the executor to run the consumer.
     *
     * @param executor
     *         The executor.
     * @return The subscribe request.
     */
    public SubscriptionRequest<T> withExecutor(Executor executor) {
        this.executor = executor;
        return this;
    }

    /**
     * Sets a consumer that receives the decoded event and transport attributes.
     *
     * @param messageConsumer the metadata-aware consumer
     * @return the request
     */
    public SubscriptionRequest<T> withMessageConsumer(BiConsumer<T, Map<String, String>> messageConsumer) {
        this.messageConsumer = messageConsumer;
        return this;
    }

    /** @return the metadata-aware consumer, if configured */
    public Optional<BiConsumer<T, Map<String, String>>> messageConsumer() {
        return Optional.ofNullable(messageConsumer);
    }

    /**
     * Gets the dead letter policy.
     *
     * @return The dead letter policy.
     */
    public DeadLetterPolicy deadLetterPolicy() {
        return deadLetterPolicy;
    }

    /**
     * Sets the dead letter policy.
     *
     * @param deadLetterPolicy
     *         The dead letter policy.
     * @return The subscribe request.
     */
    public SubscriptionRequest<T> withDeadLetterPolicy(DeadLetterPolicy deadLetterPolicy) {
        this.deadLetterPolicy = deadLetterPolicy;
        return this;
    }

    /**
     * Sets the retry template for handling retries.
     *
     * @param retryTemplate
     *         The retry template.
     * @return The subscribe request.
     */
    public SubscriptionRequest<T> withRetryTemplate(RetryTemplate retryTemplate) {
        this.retryTemplate = retryTemplate;
        return this;
    }

    /**
     * Checks if the default dead letter policy is used.
     *
     * @return True if the default dead letter policy is used, false otherwise.
     */
    public boolean isUsingDefaultDeadLetterPolicy() {
        return DEFAULT_DEAD_LETTER_POLICY.equals(deadLetterPolicy);
    }
}
