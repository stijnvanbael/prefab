package be.appify.prefab.core.kafka;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.core.domain.EventType;
import be.appify.prefab.core.evolution.EventEvolutionModule;
import be.appify.prefab.core.format.FormatDecoding;
import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.format.SerializationFormat.DecodeContext;
import be.appify.prefab.core.format.SerializationFormat.Target;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.core.format.Wire;
import be.appify.prefab.core.versioning.EventMigrator;
import be.appify.prefab.core.versioning.MessageVersions;
import be.appify.prefab.core.versioning.UnsupportedEventVersionException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Optional;
import org.apache.kafka.common.header.Headers;
import org.apache.kafka.common.serialization.Deserializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.core.convert.ConversionService;
import org.springframework.kafka.support.JacksonMapperUtils;
import tools.jackson.databind.json.JsonMapper;

/**
 * A deserializer that reads events with the {@link SerializationFormat} registered for the topic in the
 * {@link EventRegistry}. It resolves type identity and version headers, and delegates the payload to the format;
 * messages written with an older version of the event contract are migrated on the tree that the format provides.
 */
public class DynamicDeserializer implements Deserializer<Object> {
    private static final Logger log = LoggerFactory.getLogger(DynamicDeserializer.class);
    private static final String DEFAULT_TYPE_ID_HEADER = "__TypeId__";

    private final JsonMapper mapper = JacksonMapperUtils.enhancedJsonMapper().rebuild()
            .addModule(new EventEvolutionModule()).build();
    private final EventMigrator eventMigrator;
    private final SerializationFormats formats;
    private final EventRegistry eventRegistry;
    private final Wire wire;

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
        this.eventMigrator = eventMigrator;
        this.formats = formats;
        this.eventRegistry = eventRegistry;
        this.wire = Wire.kafka(kafkaProperties.buildConsumerProperties());
        formats.all().forEach(format -> format.prepare(wire));
    }

    /**
     * Constructs a deserializer with the built-in JSON and Avro formats.
     *
     * @param kafkaProperties   the Kafka properties of the consumer
     * @param conversionService converts Avro records to events
     * @param eventRegistry     the event registry for type resolution and format lookup
     */
    public DynamicDeserializer(
            KafkaProperties kafkaProperties,
            ConversionService conversionService,
            EventRegistry eventRegistry
    ) {
        this(kafkaProperties, conversionService, eventRegistry, EventMigrator.none());
    }

    /**
     * Constructs a deserializer with the built-in JSON and Avro formats that migrates older messages.
     *
     * @param kafkaProperties   the Kafka properties of the consumer
     * @param conversionService converts Avro records to events
     * @param eventRegistry     the event registry for type resolution and format lookup
     * @param eventMigrator     the migrator that reads messages written with an older version
     */
    public DynamicDeserializer(
            KafkaProperties kafkaProperties,
            ConversionService conversionService,
            EventRegistry eventRegistry,
            EventMigrator eventMigrator
    ) {
        this(kafkaProperties,
                SerializationFormats.of(new JsonFormat(), new AvroFormat(conversionService, eventRegistry)),
                eventRegistry, eventMigrator);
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
            var format = formats.get(eventRegistry.format(topic));
            var context = new DecodeContext(topic, data, metadata(headers),
                    Optional.ofNullable(headerValue(headers, DEFAULT_TYPE_ID_HEADER)), target(topic, headers), wire);
            var versions = MessageVersions.from(name -> headerValue(headers, name));
            return FormatDecoding.decode(format, context, eventMigrator, versions, mapper);
        } catch (UnknownEventTypeException | UnsupportedEventVersionException e) {
            throw e;
        } catch (RuntimeException e) {
            if (isUnknownTypeIdException(e)) {
                throw new UnknownEventTypeException(extractTypeId(e));
            }
            log.error("Failed to deserialize message from topic [{}]", topic, e);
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
