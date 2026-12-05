package be.appify.prefab.streams.kafka;

import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.core.format.Wire;
import be.appify.prefab.core.messaging.EventRegistry;
import java.util.Map;
import org.apache.kafka.common.serialization.Deserializer;
import org.apache.kafka.common.serialization.Serde;
import org.apache.kafka.common.serialization.Serializer;
import tools.jackson.databind.json.JsonMapper;

/**
 * {@link Serde} for key types, written with the {@link SerializationFormat} of the topic.
 *
 * <p>Keys of topics without a registered format, and of topics in the JSON format, are JSON documents written with
 * Jackson, which eliminates the need for manual {@code parse(String)} and {@code toString()} implementations. Keys of
 * topics in another format are written by that format.
 *
 * @param <K> the key type
 */
public class JsonKeySerde<K> implements Serde<K> {
    private final JsonKeySerializer<K> serializer;
    private final JsonKeyDeserializer<K> deserializer;

    /**
     * Constructs a new JsonKeySerde for the given key type.
     *
     * @param keyType the concrete key class
     * @param mapper  the Jackson JsonMapper to use for serialization/deserialization
     */
    public JsonKeySerde(Class<K> keyType, JsonMapper mapper) {
        this(keyType, null, SerializationFormats.of(new JsonFormat(mapper)), Map.of());
    }

    /**
     * Constructs a new key serde that writes the key with the format of the topic.
     *
     * @param keyType               the concrete key class
     * @param eventRegistry         the registry that holds the format of each topic
     * @param formats               the format beans
     * @param kafkaClientProperties the Kafka client properties of the streams application
     */
    public JsonKeySerde(
            Class<K> keyType,
            EventRegistry eventRegistry,
            SerializationFormats formats,
            Map<String, Object> kafkaClientProperties
    ) {
        var wire = Wire.kafka(kafkaClientProperties);
        formats.all().forEach(format -> format.prepare(wire));
        var formatOf = new TopicFormats(eventRegistry, formats);
        this.serializer = new JsonKeySerializer<>(formatOf, wire);
        this.deserializer = new JsonKeyDeserializer<>(keyType, formatOf, wire);
    }

    @Override
    public Serializer<K> serializer() {
        return serializer;
    }

    @Override
    public Deserializer<K> deserializer() {
        return deserializer;
    }

    private record TopicFormats(EventRegistry eventRegistry, SerializationFormats formats) {
        SerializationFormat of(String topic) {
            return formats.get(eventRegistry == null ? JsonFormat.class : eventRegistry.formatOrDefault(topic));
        }
    }

    private static class JsonKeySerializer<K> implements Serializer<K> {
        private final TopicFormats formats;
        private final Wire wire;

        JsonKeySerializer(TopicFormats formats, Wire wire) {
            this.formats = formats;
            this.wire = wire;
        }

        @Override
        public byte[] serialize(String topic, K data) {
            if (data == null) {
                return null;
            }
            try {
                return formats.of(topic).encodeKey(new SerializationFormat.EncodeKeyContext(topic, data, wire));
            } catch (Exception e) {
                throw new IllegalStateException(
                        "Failed to serialize key of type " + data.getClass().getName() + " for topic " + topic,
                        e);
            }
        }
    }

    private static class JsonKeyDeserializer<K> implements Deserializer<K> {
        private final Class<K> keyType;
        private final TopicFormats formats;
        private final Wire wire;

        JsonKeyDeserializer(Class<K> keyType, TopicFormats formats, Wire wire) {
            this.keyType = keyType;
            this.formats = formats;
            this.wire = wire;
        }

        @Override
        public K deserialize(String topic, byte[] data) {
            if (data == null) {
                return null;
            }
            try {
                return formats.of(topic).decodeKey(new SerializationFormat.DecodeKeyContext<>(topic, data, keyType, wire));
            } catch (Exception e) {
                throw new IllegalStateException(
                        "Failed to deserialize key of type " + keyType.getName() + " from topic " + topic,
                        e);
            }
        }
    }
}
