package be.appify.prefab.core.pubsub;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.core.domain.EventType;
import be.appify.prefab.core.format.FormatDecoding;
import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.format.SerializationFormat.DecodeContext;
import be.appify.prefab.core.format.SerializationFormat.Target;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.core.format.Wire;
import be.appify.prefab.core.kafka.EventRegistry;
import be.appify.prefab.core.spring.JsonUtil;
import be.appify.prefab.core.versioning.EventMigrator;
import be.appify.prefab.core.versioning.MessageVersions;
import com.google.protobuf.ByteString;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.convert.ConversionService;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * A deserializer for Pub/Sub messages that decodes events with the {@link SerializationFormat} registered for the topic
 * in the {@link EventRegistry}. It resolves type identity and version attributes and delegates the payload to the
 * format.
 */
@Component
public class PubSubDeserializer {
    private final SerializationFormats formats;
    private final EventRegistry eventRegistry;
    private final EventMigrator eventMigrator;
    private final JsonMapper jsonMapper;

    /**
     * Constructs a PubSubDeserializer that migrates messages written with an older version of the event contract.
     *
     * @param formats       the format beans
     * @param eventRegistry the event registry that holds the format of each topic
     * @param eventMigrator the migrator that reads messages written with an older version
     * @param jsonMapper    the mapper that binds migrated payloads to snapshot types
     */
    @Autowired
    public PubSubDeserializer(
            SerializationFormats formats,
            EventRegistry eventRegistry,
            EventMigrator eventMigrator,
            JsonMapper jsonMapper
    ) {
        this.formats = formats;
        this.eventRegistry = eventRegistry;
        this.eventMigrator = eventMigrator;
        this.jsonMapper = jsonMapper;
    }

    /**
     * Constructs a PubSubDeserializer with the built-in JSON and Avro formats.
     *
     * @param jsonUtil          the JsonUtil whose mapper is used for JSON
     * @param eventRegistry     the event registry that holds the format of each topic
     * @param conversionService converts Avro records to events
     */
    public PubSubDeserializer(JsonUtil jsonUtil, EventRegistry eventRegistry, ConversionService conversionService) {
        this(jsonUtil, eventRegistry, conversionService, EventMigrator.none(), JsonMapper.builder().build());
    }

    /**
     * Constructs a PubSubDeserializer with the built-in JSON and Avro formats that migrates older messages.
     *
     * @param jsonUtil          the JsonUtil whose mapper is used for JSON
     * @param eventRegistry     the event registry that holds the format of each topic
     * @param conversionService converts Avro records to events
     * @param eventMigrator     the migrator that reads messages written with an older version
     * @param jsonMapper        the mapper that binds migrated payloads to snapshot types
     */
    public PubSubDeserializer(
            JsonUtil jsonUtil,
            EventRegistry eventRegistry,
            ConversionService conversionService,
            EventMigrator eventMigrator,
            JsonMapper jsonMapper
    ) {
        this(SerializationFormats.of(new JsonFormat(jsonUtil.mapper()),
                new AvroFormat(conversionService, eventRegistry)), eventRegistry, eventMigrator, jsonMapper);
    }

    /**
     * Deserialize the given data based on the topic's format.
     *
     * @param topic the topic from which the data is being deserialized
     * @param data  the data to deserialize
     * @param type  the class of the object to return
     * @param <T>   the type of the object to return
     * @return the deserialized object
     */
    public <T> T deserialize(String topic, ByteString data, Class<T> type) {
        return deserialize(topic, data, type, Map.of());
    }

    /**
     * Deserialize the given data, reading the version attributes of the message to migrate older messages.
     *
     * @param topic      the topic from which the data is being deserialized
     * @param data       the data to deserialize
     * @param type       the class of the object to return
     * @param attributes the attributes of the Pub/Sub message
     * @param <T>        the type of the object to return
     * @return the deserialized object
     * @throws be.appify.prefab.core.versioning.UnsupportedEventVersionException if the message was written with a
     *                                                                           version that cannot be read
     */
    @SuppressWarnings("unchecked")
    public <T> T deserialize(String topic, ByteString data, Class<T> type, Map<String, String> attributes) {
        if (type.getTypeParameters().length > 0) {
            throw new IllegalArgumentException("Generic event deserialization requires an EventType: " + type.getName());
        }
        Class<?> eventType = Optional.ofNullable(attributes.get(PubSubMessageEncoder.TYPE_ATTRIBUTE))
                .flatMap(eventRegistry::typeByClassName)
                .filter(type::isAssignableFrom)
                .<Class<?>>map(resolved -> resolved)
                .orElse(type);
        return (T) decode(topic, data, Target.of(eventType), attributes);
    }

    /**
     * Reads a message for exactly one registered concrete binding.
     *
     * @param topic      source topic
     * @param data       message payload
     * @param type       consumer binding
     * @param attributes transport metadata
     * @param <T>        event type
     * @return the concretely bound payload
     */
    @SuppressWarnings("unchecked")
    public <T> T deserialize(String topic, ByteString data, EventType<T> type, Map<String, String> attributes) {
        var identity = attributes.get(EventType.HEADER);
        if (identity == null) {
            throw new IllegalArgumentException("Generic event is missing " + EventType.HEADER);
        }
        var registered = eventRegistry.concreteTypeFor(topic, identity);
        if (!registered.equals(type)) {
            throw new IllegalArgumentException("Message does not match consumer binding " + type);
        }
        return (T) decode(topic, data, Target.of(type), attributes);
    }

    private Object decode(String topic, ByteString data, Target target, Map<String, String> attributes) {
        var format = formats.get(eventRegistry.format(topic));
        var context = new DecodeContext(topic, data.toByteArray(), attributes,
                Optional.ofNullable(attributes.get(PubSubMessageEncoder.TYPE_ATTRIBUTE)), target, Wire.pubSub());
        return FormatDecoding.decode(format, context, eventMigrator, MessageVersions.from(attributes::get), jsonMapper);
    }
}
