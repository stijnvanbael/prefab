package be.appify.prefab.streams.kafka;

import be.appify.prefab.core.api.PrefabApi;
import be.appify.prefab.streams.StreamBackend;

/** The Kafka Streams backend of Prefab Streams. */
@PrefabApi
public final class KafkaStreamBackend {
    /** Identifier of the Kafka Streams backend. */
    public static final StreamBackend KAFKA = StreamBackend.named("kafka");

    private KafkaStreamBackend() {
    }
}
