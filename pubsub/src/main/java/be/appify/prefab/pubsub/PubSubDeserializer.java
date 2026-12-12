package be.appify.prefab.pubsub;

import be.appify.prefab.core.domain.EventType;
import be.appify.prefab.core.format.FormatDecoding;
import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.format.SerializationFormat.DecodeContext;
import be.appify.prefab.core.format.SerializationFormat.Target;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.core.format.Wire;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.messaging.PayloadLimit;
import be.appify.prefab.core.messaging.PayloadTooLargeException;
import be.appify.prefab.core.versioning.EventMigrator;
import be.appify.prefab.core.versioning.MessageVersions;
import com.google.protobuf.ByteString;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;
import tools.jackson.databind.json.JsonMapper;

/**
 * A deserializer for Pub/Sub messages that decodes events with the {@link SerializationFormat} registered for the topic
 * in the {@link EventRegistry}. It resolves type identity and version attributes and delegates the payload to the
 * format.
 */
@Component
public class PubSubDeserializer {
    /** The default of {@code prefab.pubsub.max-payload-size}, equal to the largest message that Pub/Sub accepts. */
    public static final DataSize DEFAULT_MAX_PAYLOAD_SIZE = DataSize.ofMegabytes(10);

    private final SerializationFormats formats;
    private final EventRegistry eventRegistry;
    private final EventMigrator eventMigrator;
    private final JsonMapper jsonMapper;
    private final PayloadLimit payloadLimit;

    /**
     * Constructs a PubSubDeserializer that migrates messages written with an older version of the event contract and
     * rejects payloads above {@link #DEFAULT_MAX_PAYLOAD_SIZE}.
     *
     * @param formats       the format beans
     * @param eventRegistry the event registry that holds the format of each topic
     * @param eventMigrator the migrator that reads messages written with an older version
     * @param jsonMapper    the mapper that binds migrated payloads to snapshot types
     */
    public PubSubDeserializer(
            SerializationFormats formats,
            EventRegistry eventRegistry,
            EventMigrator eventMigrator,
            JsonMapper jsonMapper
    ) {
        this(formats, eventRegistry, eventMigrator, jsonMapper, PayloadLimit.of(DEFAULT_MAX_PAYLOAD_SIZE));
    }

    /**
     * Constructs a PubSubDeserializer whose payload limit is read from {@code prefab.pubsub.max-payload-size}.
     *
     * @param formats       the format beans
     * @param eventRegistry the event registry that holds the format of each topic
     * @param eventMigrator the migrator that reads messages written with an older version
     * @param jsonMapper    the mapper that binds migrated payloads to snapshot types
     * @param environment   the environment with the {@code prefab.pubsub.max-payload-size} property
     */
    @Autowired
    public PubSubDeserializer(
            SerializationFormats formats,
            EventRegistry eventRegistry,
            EventMigrator eventMigrator,
            JsonMapper jsonMapper,
            Environment environment
    ) {
        this(formats, eventRegistry, eventMigrator, jsonMapper,
                PayloadLimit.configured(environment, "prefab.pubsub.max-payload-size", DEFAULT_MAX_PAYLOAD_SIZE));
    }

    /**
     * Constructs a PubSubDeserializer that rejects payloads above a limit.
     *
     * @param formats       the format beans
     * @param eventRegistry the event registry that holds the format of each topic
     * @param eventMigrator the migrator that reads messages written with an older version
     * @param jsonMapper    the mapper that binds migrated payloads to snapshot types
     * @param payloadLimit  the largest payload that is decoded
     */
    public PubSubDeserializer(
            SerializationFormats formats,
            EventRegistry eventRegistry,
            EventMigrator eventMigrator,
            JsonMapper jsonMapper,
            PayloadLimit payloadLimit
    ) {
        this.formats = formats;
        this.eventRegistry = eventRegistry;
        this.eventMigrator = eventMigrator;
        this.jsonMapper = jsonMapper;
        this.payloadLimit = payloadLimit;
    }

    /**
     * Checks that a payload is within the limit, without reading it.
     *
     * @param data the payload of a message
     * @throws PayloadTooLargeException if the payload is larger than the limit
     */
    public void requireWithinLimit(ByteString data) {
        payloadLimit.check(data.size());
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
        requireWithinLimit(data);
        var format = formats.get(eventRegistry.format(topic));
        var context = new DecodeContext(topic, data.toByteArray(), attributes,
                Optional.ofNullable(attributes.get(PubSubMessageEncoder.TYPE_ATTRIBUTE)), target, Wire.pubSub());
        return FormatDecoding.decode(format, context, eventMigrator, MessageVersions.from(attributes::get), jsonMapper);
    }
}
