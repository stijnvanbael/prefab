package be.appify.prefab.streams.kafka;

import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.core.format.Wire;
import be.appify.prefab.core.messaging.EventRegistry;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.apache.kafka.common.serialization.Deserializer;
import org.apache.kafka.common.serialization.Serde;
import org.apache.kafka.common.serialization.Serializer;

/**
 * The serialization format of a state type that declares {@code @StreamState(format = ...)}, for the Kafka state
 * stores and changelog topics of that type.
 *
 * <p>Kafka Streams hands a serde the name of the changelog topic. The first time a topic is seen its format is
 * registered in the {@link EventRegistry}, so that the key serde of the store writes keys in the same format. The state
 * type is not registered for the topic: the changelog is internal, and a type that is also written to a topic of its
 * own must keep resolving to that topic. A store carries no transport metadata: values are decoded for the known state
 * type with empty metadata.
 *
 * @param <V> the state type
 */
final class StateFormat<V> {
    private final Class<V> type;
    private final Class<? extends SerializationFormat> formatType;
    private final SerializationFormats formats;
    private final EventRegistry registry;
    private final Wire wire;
    private final Set<String> registered = ConcurrentHashMap.newKeySet();

    StateFormat(
            Class<V> type,
            Class<? extends SerializationFormat> formatType,
            SerializationFormats formats,
            EventRegistry registry,
            Map<String, Object> kafkaClientProperties
    ) {
        this.type = type;
        this.formatType = formatType;
        this.formats = formats;
        this.registry = registry;
        this.wire = Wire.kafka(kafkaClientProperties);
    }

    Serde<V> valueSerde() {
        Serializer<V> serializer = (topic, value) -> {
            if (value == null) {
                return null;
            }
            register(topic);
            return format().encode(new SerializationFormat.EncodeContext(topic, value, wire)).payload();
        };
        Deserializer<V> deserializer = (topic, bytes) -> {
            if (bytes == null) {
                return null;
            }
            register(topic);
            return decode(topic, bytes);
        };
        return new SerdeAdapter<>(serializer, deserializer);
    }

    /** Makes sure the topic is known with this format before the key serde looks it up. */
    <K> Serde<K> registeringKeys(Serde<K> keys) {
        Serializer<K> serializer = (topic, key) -> {
            register(topic);
            return keys.serializer().serialize(topic, key);
        };
        Deserializer<K> deserializer = (topic, bytes) -> {
            register(topic);
            return keys.deserializer().deserialize(topic, bytes);
        };
        return new SerdeAdapter<>(serializer, deserializer);
    }

    @SuppressWarnings("unchecked")
    private V decode(String topic, byte[] bytes) {
        var context = new SerializationFormat.DecodeContext(
                topic, bytes, Map.of(), Optional.empty(), SerializationFormat.Target.of(type), wire);
        return (V) format().decode(context);
    }

    private SerializationFormat format() {
        return formats.get(formatType);
    }

    private void register(String topic) {
        if (!registered.add(topic)) {
            return;
        }
        if (registry.contains(topic) && !formatType.equals(registry.format(topic))) {
            registered.remove(topic);
            throw new IllegalStateException(("Topic %s of the state store of %s is registered in %s, but "
                    + "@StreamState selects %s").formatted(topic, type.getName(), registry.format(topic).getName(),
                    formatType.getName()));
        }
        if (!registry.contains(topic)) {
            registry.register(topic, formatType);
        }
    }
}
