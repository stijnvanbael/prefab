package be.appify.prefab.core.sns;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.domain.DomainEventDispatcher;
import be.appify.prefab.core.domain.EventType;
import be.appify.prefab.core.domain.MessageLineage;
import be.appify.prefab.core.serialization.ConcreteEventSupport;
import io.awspring.cloud.sns.core.SnsNotification;
import io.awspring.cloud.sns.core.SnsTemplate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Generic SNS publisher that dispatches domain events whose type is registered
 * in {@link SqsUtil} directly to the corresponding SNS topic.
 *
 * <p>Implements {@link DomainEventDispatcher} so that {@code SpringDomainEventPublisher}
 * can route {@code @Event}-annotated records here without going through the Spring
 * application-event bus.
 */
@Component
@ConditionalOnClass(SnsTemplate.class)
public class GenericSnsPublisher implements DomainEventDispatcher {
    private static final Logger log = LoggerFactory.getLogger(GenericSnsPublisher.class);
    private static final String DEFAULT_FIFO_MESSAGE_GROUP_ID = "prefab-default";

    private final SnsTemplate snsTemplate;
    private final SqsUtil sqsUtil;
    private final SnsMessageEncoder encoder;
    private final ConcurrentMap<String, String> topicArnCache = new ConcurrentHashMap<>();

    @Autowired
    public GenericSnsPublisher(
            SnsTemplate snsTemplate,
            SqsUtil sqsUtil,
            SnsSerializer snsSerializer,
            MessageLineage messageLineage
    ) {
        this.snsTemplate = snsTemplate;
        this.sqsUtil = sqsUtil;
        this.encoder = new SnsMessageEncoder(snsSerializer, messageLineage);
    }

    /** Creates a publisher with lineage disabled for direct construction and legacy integrations. */
    public GenericSnsPublisher(SnsTemplate snsTemplate, SqsUtil sqsUtil, SnsSerializer snsSerializer) {
        this(snsTemplate, sqsUtil, snsSerializer, new MessageLineage(false));
    }

    @Override
    public boolean canDispatch(Class<?> eventType) {
        return sqsUtil.hasTopicForType(eventType);
    }

    @Override
    public boolean canDispatch(EventType<?> eventType) {
        return sqsUtil.hasTopicForType(eventType)
                && ConcreteEventSupport.usesPlatform(eventType, Event.Platform.SNS_SQS);
    }

    @Override
    public void dispatch(Object event, String... topicOverrides) {
        var topics = topicOverrides.length > 0 ? List.of(topicOverrides) : sqsUtil.topicsForDispatch(event);
        publishToTopics(event, topics);
    }

    private void publishToTopics(Object event, List<String> topics) {
        if (topics.isEmpty()) {
            return;
        }
        var partitioned = sqsUtil.hasPartitioningKey(event);
        var partitioningKey = partitioned ? sqsUtil.keyFor(event) : Optional.<String>empty();
        if (partitioned && partitioningKey.filter(key -> !key.isBlank() && key.length() <= 128).isEmpty()) {
            throw new IllegalStateException(
                    "Partitioning key must be non-blank and at most 128 characters for FIFO SNS/SQS events");
        }
        for (var resolvedTopic : topics) {
            var fifo = partitioned || resolvedTopic.endsWith(".fifo");
            var cacheKey = fifo && !resolvedTopic.endsWith(".fifo") ? resolvedTopic + ".fifo" : resolvedTopic;
            var topicArn = topicArnCache.computeIfAbsent(
                    cacheKey,
                    ignored -> fifo
                            ? sqsUtil.ensureTopicExists(resolvedTopic, true)
                            : sqsUtil.ensureTopicExists(resolvedTopic));
            log.debug("Publishing event {} on topic {}", event, topicArn);
            var message = encoder.encode(resolvedTopic, event);
            var payload = message.payload();
            var versionHeaders = message.headers();
            var subject = message.subject();
            CompletableFuture.runAsync(() -> {
                if (!fifo && versionHeaders.isEmpty()) {
                    snsTemplate.sendNotification(topicArn, payload, subject);
                } else {
                    var notification = SnsNotification.builder(payload).subject(subject);
                    if (!versionHeaders.isEmpty()) {
                        notification.headers(Map.copyOf(versionHeaders));
                    }
                    if (fifo) {
                        notification.groupId(partitioningKey.orElse(DEFAULT_FIFO_MESSAGE_GROUP_ID))
                                .deduplicationId(UUID.randomUUID().toString());
                    }
                    snsTemplate.sendNotification(topicArn, notification.build());
                }
            }).join();
        }
    }
}
