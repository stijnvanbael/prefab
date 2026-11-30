package be.appify.prefab.core.sns;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.core.format.Wire;
import be.appify.prefab.core.kafka.EventRegistry;
import be.appify.prefab.core.serialization.ConcreteEventSupport;
import be.appify.prefab.core.spring.JsonUtil;
import io.awspring.cloud.sns.core.SnsTemplate;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.core.convert.ConversionService;
import org.springframework.stereotype.Component;

/**
 * A serializer for SNS messages that encodes events with the {@link SerializationFormat} registered for the topic in
 * the {@link EventRegistry}. SNS bodies are text, so the payload of a binary format is base64-encoded. If the topic is
 * not registered, JSON is used.
 */
@Component
@ConditionalOnClass(SnsTemplate.class)
public class SnsSerializer {
    private final SerializationFormats formats;
    private final EventRegistry eventRegistry;

    /**
     * Constructs a SnsSerializer.
     *
     * @param formats       the format beans
     * @param eventRegistry the event registry that holds the format of each topic
     */
    @Autowired
    public SnsSerializer(SerializationFormats formats, EventRegistry eventRegistry) {
        this.formats = formats;
        this.eventRegistry = eventRegistry;
    }

    /**
     * Constructs a SnsSerializer with the built-in JSON and Avro formats.
     *
     * @param jsonUtil          the JsonUtil whose mapper is used for JSON
     * @param eventRegistry     the event registry that holds the format of each topic
     * @param conversionService converts events to Avro records
     */
    public SnsSerializer(JsonUtil jsonUtil, EventRegistry eventRegistry, ConversionService conversionService) {
        this(SerializationFormats.of(new JsonFormat(jsonUtil.mapper()),
                new AvroFormat(conversionService, eventRegistry)), eventRegistry);
    }

    /**
     * Serialize the given data to a String based on the topic's format.
     *
     * @param topic the topic to which the data is being serialized
     * @param data  the data to serialize
     * @return the serialized String, or null if data is null
     */
    public String serialize(String topic, Object data) {
        return encode(topic, data).payload();
    }

    /**
     * Encodes the given data and returns, next to the body, the message attributes that the format wants on the
     * message: the content type and any format metadata.
     *
     * @param topic the topic to which the data is being serialized
     * @param data  the data to serialize
     * @return the message body, which is {@code null} for {@code null}, and the attributes
     */
    public Message encode(String topic, Object data) {
        var payload = ConcreteEventSupport.payloadFor(topic, data, eventRegistry);
        if (payload == null) {
            return new Message(null, Map.of());
        }
        if (payload instanceof String string) {
            return new Message(string, Map.of());
        }
        var type = eventRegistry.formatOrDefault(topic);
        var encoded = formats.encode(type, topic, data, Wire.snsSqs());
        var body = formats.get(type).binary()
                ? Base64.getEncoder().encodeToString(encoded.payload())
                : new String(encoded.payload(), StandardCharsets.UTF_8);
        return new Message(body, encoded.metadata());
    }

    /**
     * An encoded SNS message body.
     *
     * @param payload    the body
     * @param attributes the message attributes of the format
     */
    public record Message(String payload, Map<String, String> attributes) {
        /** Copies the attributes. */
        public Message {
            attributes = Map.copyOf(attributes);
        }
    }
}
