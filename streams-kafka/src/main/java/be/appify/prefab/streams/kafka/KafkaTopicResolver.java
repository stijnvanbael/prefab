package be.appify.prefab.streams.kafka;

import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.domain.EventType;

/** Resolves event type to topic for streams source/sink operations. */
public class KafkaTopicResolver {
    private final EventRegistry eventRegistry;

    /**
     * Constructs a new KafkaTopicResolver.
     *
     * @param eventRegistry
     *         registry that tracks event type registrations
     */
    public KafkaTopicResolver(EventRegistry eventRegistry) {
        this.eventRegistry = eventRegistry;
    }

    /**
     * Resolves the topic for the given event class.
     *
     * @param type
     *         event class
     * @return topic name
     */
    public String topicForType(Class<?> type) {
        return eventRegistry.topicForType(type);
    }

    /** @param type concrete event binding @return its single topic */
    public String topicForType(EventType<?> type) {
        return eventRegistry.topicForType(type);
    }

    /**
     * Returns whether a serialization format is registered for the given topic.
     *
     * @param topic
     *         topic name
     * @return {@code true} when the topic has a configured serialization format
     */
    public boolean hasSerializationForTopic(String topic) {
        return eventRegistry.contains(topic);
    }
}
