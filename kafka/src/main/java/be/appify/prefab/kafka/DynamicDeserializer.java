package be.appify.prefab.kafka;

import be.appify.prefab.core.domain.EventType;
import be.appify.prefab.core.evolution.EventEvolutionModule;
import be.appify.prefab.core.format.FormatDecoding;
import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.format.SerializationFormat.DecodeContext;
import be.appify.prefab.core.format.SerializationFormat.Target;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.core.format.Wire;
import be.appify.prefab.core.versioning.EventMigrator;
import be.appify.prefab.core.versioning.MessageVersions;
import be.appify.prefab.core.versioning.UnsupportedEventVersionException;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.messaging.FailureSummary;
import be.appify.prefab.core.messaging.PayloadLimit;
import be.appify.prefab.core.messaging.PayloadTooLargeException;
import be.appify.prefab.core.messaging.UnknownEventTypeException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Optional;
import org.apache.kafka.common.header.Headers;
import org.apache.kafka.common.serialization.Deserializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.kafka.autoconfigure.KafkaConfigBuilder;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.kafka.support.JacksonMapperUtils;
import org.springframework.util.unit.DataSize;
import tools.jackson.databind.json.JsonMapper;

/**
 * A deserializer that reads events with the {@link SerializationFormat} registered for the topic in the
 * {@link EventRegistry}. It resolves type identity and version headers, and delegates the payload to the format;
 * messages written with an older version of the event contract are migrated on the tree that the format provides.
 */
public class DynamicDeserializer implements Deserializer<Object> {
    private static final Logger log = LoggerFactory.getLogger(DynamicDeserializer.class);
    private static final String DEFAULT_TYPE_ID_HEADER = "__TypeId__";

    /** The default of {@code prefab.kafka.max-payload-size}, equal to Kafka's default broker limit for a message. */
    public static final DataSize DEFAULT_MAX_PAYLOAD_SIZE = DataSize.ofMegabytes(1);

    private final JsonMapper mapper = JacksonMapperUtils.enhancedJsonMapper().rebuild()
            .addModule(new EventEvolutionModule()).build();
    private final EventMigrator eventMigrator;
    private final SerializationFormats formats;
    private final EventRegistry eventRegistry;
    private final Wire wire;
    private final PayloadLimit payloadLimit;

    /**
     * Constructs a deserializer that uses the given formats.
     *
     * @param kafkaProperties the Kafka properties of the consumer
     * @param formats         the format beans
     * @param eventRegistry   the event registry for type resolution and format lookup
     * @param eventMigrator   the migrator that reads messages written with an older version
     */
    public DynamicDeserializer(
            KafkaProperties kafkaProperties,
            SerializationFormats formats,
            EventRegistry eventRegistry,
            EventMigrator eventMigrator
    ) {
        this(kafkaProperties, formats, eventRegistry, eventMigrator, PayloadLimit.of(DEFAULT_MAX_PAYLOAD_SIZE));
    }

    /**
     * Constructs a deserializer that uses the given formats and rejects payloads above a limit.
     *
     * @param kafkaProperties the Kafka properties of the consumer
     * @param formats         the format beans
     * @param eventRegistry   the event registry for type resolution and format lookup
     * @param eventMigrator   the migrator that reads messages written with an older version
     * @param payloadLimit    the largest payload that is decoded
     */
    public DynamicDeserializer(
            KafkaProperties kafkaProperties,
            SerializationFormats formats,
            EventRegistry eventRegistry,
            EventMigrator eventMigrator,
            PayloadLimit payloadLimit
    ) {
        this.payloadLimit = payloadLimit;
        this.eventMigrator = eventMigrator;
        this.formats = formats;
        this.eventRegistry = eventRegistry;
        this.wire = Wire.kafka(KafkaConfigBuilder.of(kafkaProperties).consumer().build());
        formats.all().forEach(format -> format.prepare(wire));
    }

    /**
     * Deserialize the given byte array based on the topic's format.
     *
     * @param topic the topic from which the data is being deserialized
     * @param data  the byte array to deserialize
     * @return the deserialized object
     */
    @Override
    public Object deserialize(String topic, byte[] data) {
        return deserialize(topic, null, data);
    }

    /**
     * Deserialize the given byte array, reading the version headers of the record to migrate older messages.
     *
     * @param topic   the topic from which the data is being deserialized
     * @param headers the headers of the record, may be {@code null}
     * @param data    the byte array to deserialize
     * @return the deserialized object
     */
    @Override
    public Object deserialize(String topic, Headers headers, byte[] data) {
        if (data == null) {
            return null;
        }
        try {
            payloadLimit.check(data);
            var format = formats.get(eventRegistry.format(topic));
            var context = new DecodeContext(topic, data, metadata(headers),
                    Optional.ofNullable(headerValue(headers, DEFAULT_TYPE_ID_HEADER)), target(topic, headers), wire);
            var versions = MessageVersions.from(name -> headerValue(headers, name));
            return FormatDecoding.decode(format, context, eventMigrator, versions, mapper);
        } catch (UnknownEventTypeException | UnsupportedEventVersionException | PayloadTooLargeException e) {
            throw e;
        } catch (RuntimeException e) {
            if (isUnknownTypeIdException(e)) {
                throw new UnknownEventTypeException(extractTypeId(e));
            }
            // The message of a decoding failure can quote the payload, which can contain personal data.
            log.error("Failed to deserialize message from topic [{}]: {}", topic, FailureSummary.of(e));
            throw e;
        }
    }

    private Target target(String topic, Headers headers) {
        var identity = headerValue(headers, EventType.HEADER);
        if (identity != null) {
            return Target.of(eventRegistry.concreteTypeFor(topic, identity));
        }
        if (eventRegistry.hasConcreteTypes(topic) && !eventRegistry.hasTypeForTopic(topic)) {
            throw new IllegalArgumentException("Generic event on " + topic + " is missing " + EventType.HEADER);
        }
        var topicType = eventRegistry.typeFor(topic);
        Class<?> resolved = Optional.ofNullable(headerValue(headers, DEFAULT_TYPE_ID_HEADER))
                .flatMap(eventRegistry::typeByClassName)
                .filter(topicType::isAssignableFrom)
                .orElse(topicType);
        return Target.of(resolved);
    }

    private static java.util.Map<String, String> metadata(Headers headers) {
        var metadata = new HashMap<String, String>();
        if (headers != null) {
            headers.forEach(header -> {
                if (header.value() != null) {
                    metadata.put(header.key(), new String(header.value(), StandardCharsets.UTF_8));
                }
            });
        }
        return metadata;
    }

    private static String headerValue(Headers headers, String name) {
        var header = headers == null ? null : headers.lastHeader(name);
        return header == null || header.value() == null ? null : new String(header.value(), StandardCharsets.UTF_8);
    }

    /**
     * Adapts this deserializer to another value type.
     *
     * @param <T> the value type
     * @return this deserializer
     */
    @SuppressWarnings("unchecked")
    public <T> Deserializer<T> adapt() {
        return (Deserializer<T>) this;
    }

    private static boolean isUnknownTypeIdException(Throwable e) {
        while (e != null) {
            if ("tools.jackson.databind.exc.InvalidTypeIdException".equals(e.getClass().getName())) {
                return true;
            }
            e = e.getCause();
        }
        return false;
    }

    private static String extractTypeId(RuntimeException e) {
        var cause = (Throwable) e;
        while (cause != null) {
            if ("tools.jackson.databind.exc.InvalidTypeIdException".equals(cause.getClass().getName())) {
                return cause.getMessage() != null ? cause.getMessage() : "unknown";
            }
            cause = cause.getCause();
        }
        return "unknown";
    }
}
