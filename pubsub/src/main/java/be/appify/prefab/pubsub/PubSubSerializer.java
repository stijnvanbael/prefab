package be.appify.prefab.pubsub;

import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.core.format.Wire;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.serialization.ConcreteEventSupport;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * A serializer for Pub/Sub messages that encodes events with the {@link SerializationFormat} registered for the topic
 * in the {@link EventRegistry}.
 */
@Component
public class PubSubSerializer {
    private final SerializationFormats formats;
    private final EventRegistry eventRegistry;

    /**
     * Constructs a PubSubSerializer.
     *
     * @param formats       the format beans
     * @param eventRegistry the event registry that holds the format of each topic
     */
    @Autowired
    public PubSubSerializer(SerializationFormats formats, EventRegistry eventRegistry) {
        this.formats = formats;
        this.eventRegistry = eventRegistry;
    }

    /**
     * Serialize the given data based on its type and the topic's format.
     *
     * @param topic the topic to which the data is being serialized
     * @param data  the data to serialize
     * @return the serialized byte array
     */
    public byte[] serialize(String topic, Object data) {
        return encode(topic, data).payload();
    }

    /**
     * Encodes the given data and returns, next to the payload, the attributes that the format wants on the message:
     * the content type and any format metadata. Strings and byte arrays are sent as they are, without attributes.
     *
     * @param topic the topic to which the data is being serialized
     * @param data  the data to serialize
     * @return the payload and the message attributes of the format, the payload is {@code null} for {@code null}
     */
    public SerializationFormat.Encoded encode(String topic, Object data) {
        var payload = ConcreteEventSupport.payloadFor(topic, data, eventRegistry);
        return switch (payload) {
            case null -> new SerializationFormat.Encoded(null, Map.of());
            case String string -> SerializationFormat.Encoded.of(string.getBytes(StandardCharsets.UTF_8));
            case byte[] bytes -> SerializationFormat.Encoded.of(bytes);
            default -> formats.encode(eventRegistry.format(topic),
                    new SerializationFormat.EncodeContext(topic, data, Wire.pubSub()));
        };
    }
}
