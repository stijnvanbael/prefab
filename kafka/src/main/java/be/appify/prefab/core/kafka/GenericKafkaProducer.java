package be.appify.prefab.core.kafka;

import be.appify.prefab.core.domain.DomainEventDispatcher;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.domain.EventType;
import be.appify.prefab.core.domain.MessageLineage;
import be.appify.prefab.core.serialization.ConcreteEventSupport;
import be.appify.prefab.core.messaging.EventRegistry;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Generic Kafka producer that dispatches domain events whose type is registered
 * in the {@link EventRegistry} directly to the corresponding Kafka topic.
 *
 * <p>Implements {@link DomainEventDispatcher} so that {@code SpringDomainEventPublisher}
 * can route {@code @Event}-annotated records here without going through the Spring
 * application-event bus.
 */
@Component
@ConditionalOnClass(KafkaTemplate.class)
public class GenericKafkaProducer implements DomainEventDispatcher {
    private static final Logger log = LoggerFactory.getLogger(GenericKafkaProducer.class);

    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final EventRegistry eventRegistry;
    private final MessageLineage messageLineage;

    /** Creates a producer with lineage support. */
    @Autowired
    public GenericKafkaProducer(
            KafkaTemplate<String, Object> kafkaTemplate,
            EventRegistry eventRegistry,
            MessageLineage messageLineage
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.eventRegistry = eventRegistry;
        this.messageLineage = messageLineage;
    }

    /**
     * Creates a producer with lineage disabled for direct construction and legacy integrations.
     */
    public GenericKafkaProducer(KafkaTemplate<String, Object> kafkaTemplate, EventRegistry eventRegistry) {
        this(kafkaTemplate, eventRegistry, new MessageLineage(false));
    }

    @Override
    public boolean canDispatch(Class<?> eventType) {
        return eventRegistry.hasTopicForType(eventType);
    }

    @Override
    public boolean canDispatch(EventType<?> eventType) {
        return !eventRegistry.topicsForType(eventType).isEmpty()
                && ConcreteEventSupport.usesPlatform(eventType, Event.Platform.KAFKA);
    }

    @Override
    public void dispatch(Object event, String... topicOverrides) {
        var topics = topicOverrides.length > 0 ? List.of(topicOverrides) : eventRegistry.topicsForDispatch(event);
        publishToTopics(event, topics);
    }

    private void publishToTopics(Object event, List<String> topics) {
        for (var topic : topics) {
            log.debug("Publishing event {} on topic {}", event, topic);
            var key = eventRegistry.keyFor(event).orElse(null);
            var lineageHeaders = messageLineage.outgoingHeaders();
            if (lineageHeaders.isEmpty()) {
                kafkaTemplate.send(topic, key, event).join();
            } else {
                var record = new ProducerRecord<String, Object>(topic, null, null, key, event);
                lineageHeaders.forEach((name, value) ->
                        record.headers().add(name, value.getBytes(StandardCharsets.UTF_8)));
                kafkaTemplate.send(record).join();
            }
        }
    }
}
