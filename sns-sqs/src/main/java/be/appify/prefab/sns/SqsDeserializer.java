package be.appify.prefab.sns;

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
import be.appify.prefab.core.messaging.UnknownEventTypeException;
import be.appify.prefab.core.versioning.EventMigrator;
import be.appify.prefab.core.versioning.MessageVersions;
import io.awspring.cloud.sns.core.SnsTemplate;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * A deserializer for SQS messages that decodes events with the {@link SerializationFormat} registered for the topic
 * in the {@link EventRegistry}. If the topic is not registered, JSON is used. The payload of a binary format is
 * base64-encoded in the SQS body. Type-name allowlist validation is delegated to the {@link EventRegistry}.
 */
@Component
@ConditionalOnClass(SnsTemplate.class)
public class SqsDeserializer {
    /** The default of {@code prefab.sns-sqs.max-payload-size}, equal to the largest message that SQS accepts. */
    public static final DataSize DEFAULT_MAX_PAYLOAD_SIZE = DataSize.ofMegabytes(1);

    private final SerializationFormats formats;
    private final EventRegistry eventRegistry;
    private final EventMigrator eventMigrator;
    private final JsonMapper jsonMapper;
    private final PayloadLimit payloadLimit;

    /**
     * Constructs a SqsDeserializer that migrates messages written with an older version of the event contract and
     * rejects bodies above {@link #DEFAULT_MAX_PAYLOAD_SIZE}.
     *
     * @param formats       the format beans
     * @param eventRegistry the event registry that holds the format of each topic
     * @param eventMigrator the migrator that reads messages written with an older version
     * @param jsonMapper    the mapper that parses envelopes and binds migrated payloads to snapshot types
     */
    public SqsDeserializer(
            SerializationFormats formats,
            EventRegistry eventRegistry,
            EventMigrator eventMigrator,
            JsonMapper jsonMapper
    ) {
        this(formats, eventRegistry, eventMigrator, jsonMapper, PayloadLimit.of(DEFAULT_MAX_PAYLOAD_SIZE));
    }

    /**
     * Constructs a SqsDeserializer whose payload limit is read from {@code prefab.sns-sqs.max-payload-size}.
     *
     * @param formats       the format beans
     * @param eventRegistry the event registry that holds the format of each topic
     * @param eventMigrator the migrator that reads messages written with an older version
     * @param jsonMapper    the mapper that parses envelopes and binds migrated payloads to snapshot types
     * @param environment   the environment with the {@code prefab.sns-sqs.max-payload-size} property
     */
    @Autowired
    public SqsDeserializer(
            SerializationFormats formats,
            EventRegistry eventRegistry,
            EventMigrator eventMigrator,
            JsonMapper jsonMapper,
            Environment environment
    ) {
        this(formats, eventRegistry, eventMigrator, jsonMapper,
                PayloadLimit.configured(environment, "prefab.sns-sqs.max-payload-size", DEFAULT_MAX_PAYLOAD_SIZE));
    }

    /**
     * Constructs a SqsDeserializer that rejects bodies above a limit.
     *
     * @param formats       the format beans
     * @param eventRegistry the event registry that holds the format of each topic
     * @param eventMigrator the migrator that reads messages written with an older version
     * @param jsonMapper    the mapper that parses envelopes and binds migrated payloads to snapshot types
     * @param payloadLimit  the largest message body that is read
     */
    public SqsDeserializer(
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
     * Checks that a message body is within the limit, without reading it.
     *
     * @param body the raw SQS message body
     * @throws PayloadTooLargeException if the body is larger than the limit
     */
    public void requireWithinLimit(String body) {
        payloadLimit.check(body);
    }

    /**
     * Deserialize the given raw SQS message body based on the topic's format. The body may be an SNS notification
     * envelope (with {@code Message} and optional {@code Subject} fields) or a raw payload.
     *
     * @param topic the topic from which the data is being deserialized
     * @param body  the raw SQS message body to deserialize
     * @param type  the base class to deserialize into
     * @param <T>   the type of the object to return
     * @return the deserialized object
     */
    @SuppressWarnings("unchecked")
    public <T> T deserialize(String topic, String body, Class<T> type) {
        if (type.getTypeParameters().length > 0) {
            throw new IllegalArgumentException("Generic event deserialization requires an EventType: " + type.getName());
        }
        var envelope = extractEnvelope(body);
        return (T) decode(topic, envelope, Target.of(resolveEventType(envelope.subject(), type)));
    }

    /**
     * Reads a notification for one registered concrete binding, skipping other bindings on the same topic.
     *
     * @param topic source topic
     * @param body  SNS notification envelope
     * @param type  consumer binding
     * @param <T>   event type
     * @return the bound payload, empty only for a different registered binding
     */
    @SuppressWarnings("unchecked")
    public <T> Optional<T> deserializeMatching(String topic, String body, EventType<T> type) {
        var envelope = extractEnvelope(body);
        var identity = envelope.attributes().get(EventType.HEADER);
        if (identity == null) {
            throw new IllegalArgumentException("Generic event is missing " + EventType.HEADER);
        }
        var registered = eventRegistry.concreteTypeFor(topic, identity);
        if (!registered.equals(type)) {
            return Optional.empty();
        }
        return Optional.of((T) decode(topic, envelope, Target.of(type)));
    }

    private Object decode(String topic, SqsNotification envelope, Target target) {
        var format = formats.get(eventRegistry.formatOrDefault(topic));
        var payload = format.binary()
                ? Base64.getDecoder().decode(envelope.payload())
                : envelope.payload().getBytes(StandardCharsets.UTF_8);
        var context = new DecodeContext(topic, payload, envelope.attributes(), Optional.ofNullable(envelope.subject()),
                target, Wire.snsSqs());
        return FormatDecoding.decode(format, context, eventMigrator,
                MessageVersions.from(envelope.attributes()::get), jsonMapper);
    }

    private Class<?> resolveEventType(String typeName, Class<?> type) {
        if (typeName == null) {
            return type;
        }
        var resolved = eventRegistry.typeByClassName(typeName)
                .orElseThrow(() -> new UnknownEventTypeException(typeName));
        return type.isAssignableFrom(resolved) ? resolved : type;
    }

    /**
     * Reads the SNS notification envelope of an SQS message body, without deserializing its payload. A body that is
     * not an envelope (raw message delivery) is returned as the payload, without subject and attributes.
     *
     * @param body the raw SQS message body
     * @return the envelope
     */
    public SqsNotification parseNotification(String body) {
        return extractEnvelope(body);
    }

    private SqsNotification extractEnvelope(String body) {
        requireWithinLimit(body);
        if (!body.stripLeading().startsWith("{")) {
            return new SqsNotification(body, null, Map.of());
        }
        var parsed = jsonMapper.readTree(body);
        if (!parsed.isObject() || !parsed.has("Message")) {
            return new SqsNotification(body, null, Map.of());
        }
        var message = parsed.get("Message");
        if (!message.isString()) {
            throw new IllegalArgumentException("SNS notification Message must be a string");
        }
        var subject = parsed.get("Subject");
        return new SqsNotification(message.asText(), subject == null ? null : subject.asText(),
                messageAttributes(parsed.get("MessageAttributes")));
    }

    private static Map<String, String> messageAttributes(JsonNode attributes) {
        var result = new HashMap<String, String>();
        if (attributes != null && attributes.isObject()) {
            attributes.properties().forEach(entry -> {
                var value = entry.getValue().get("Value");
                if (value != null && value.isString()) {
                    result.put(entry.getKey(), value.asText());
                }
            });
        }
        return result;
    }
}
