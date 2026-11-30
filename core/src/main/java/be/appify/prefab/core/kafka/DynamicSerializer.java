package be.appify.prefab.core.kafka;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.core.domain.EventType;
import be.appify.prefab.core.domain.TypedEvent;
import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.core.format.Wire;
import be.appify.prefab.core.serialization.ConcreteEventSupport;
import be.appify.prefab.core.versioning.EventVersions;
import java.nio.charset.StandardCharsets;
import org.apache.kafka.common.header.Headers;
import org.apache.kafka.common.serialization.Serializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.core.convert.ConversionService;

/**
 * A Kafka serializer that encodes events with the {@link SerializationFormat} registered for the topic in the
 * {@link EventRegistry}. It keeps type identity and version headers, stamps the content type of the format, and passes
 * the metadata of the format through as headers. Strings and byte arrays are written as they are.
 */
public class DynamicSerializer implements Serializer<Object> {
    private final StringSerializer stringSerializer = new StringSerializer();
    private final SerializationFormats formats;
    private final EventRegistry eventRegistry;
    private final Wire wire;

    /**
     * Constructs a serializer that uses the given formats.
     *
     * @param kafkaProperties the Kafka properties of the producer
     * @param formats         the format beans
     * @param eventRegistry   the event registry that holds the format of each topic
     */
    public DynamicSerializer(
            KafkaProperties kafkaProperties,
            SerializationFormats formats,
            EventRegistry eventRegistry
    ) {
        this.formats = formats;
        this.eventRegistry = eventRegistry;
        this.wire = Wire.kafka(kafkaProperties.buildProducerProperties());
        formats.all().forEach(format -> format.prepare(wire));
    }

    /**
     * Constructs a serializer with the built-in JSON and Avro formats.
     *
     * @param kafkaProperties   the Kafka properties of the producer
     * @param conversionService converts events to Avro records
     * @param eventRegistry     the event registry that holds the format of each topic
     */
    public DynamicSerializer(
            KafkaProperties kafkaProperties,
            ConversionService conversionService,
            EventRegistry eventRegistry
    ) {
        this(kafkaProperties,
                SerializationFormats.of(new JsonFormat(), new AvroFormat(conversionService, eventRegistry)),
                eventRegistry);
    }

    /**
     * Serialize the given data based on its type.
     *
     * @param topic the topic to which the data is being serialized
     * @param data  the data to serialize
     * @return the serialized byte array
     */
    @Override
    public byte[] serialize(String topic, Object data) {
        ConcreteEventSupport.payloadFor(topic, data, eventRegistry);
        if (data instanceof TypedEvent<?>) {
            throw new IllegalArgumentException("Generic event serialization requires headers for " + EventType.HEADER);
        }
        return switch (data) {
            case null -> null;
            case String string -> stringSerializer.serialize(topic, string);
            case byte[] bytes -> bytes;
            default -> encode(topic, data).payload();
        };
    }

    /**
     * Serialize the given data and stamp the identity, version and format headers of the event on the record.
     *
     * @param topic   the topic to which the data is being serialized
     * @param headers the headers of the record
     * @param data    the data to serialize
     * @return the serialized byte array
     */
    @Override
    public byte[] serialize(String topic, Headers headers, Object data) {
        ConcreteEventSupport.payloadFor(topic, data, eventRegistry);
        if (data instanceof TypedEvent<?> typed) {
            if (headers == null) {
                throw new IllegalArgumentException("Generic event serialization requires " + EventType.HEADER);
            }
            put(headers, EventType.HEADER, typed.type().id());
            EventVersions.headersFor(typed).forEach((name, value) -> put(headers, name, value));
            return stampedPayload(topic, headers, typed);
        }
        if (data == null || data instanceof String || data instanceof byte[]) {
            return serialize(topic, data);
        }
        if (headers == null) {
            return serialize(topic, data);
        }
        EventVersions.headersFor(data).forEach((name, value) -> put(headers, name, value));
        return stampedPayload(topic, headers, data);
    }

    private byte[] stampedPayload(String topic, Headers headers, Object publication) {
        var encoded = formats.encode(eventRegistry.formatOrDefault(topic), topic, publication, wire);
        encoded.metadata().forEach((name, value) -> put(headers, name, value));
        return encoded.payload();
    }

    private SerializationFormat.Encoded encode(String topic, Object data) {
        return formatFor(topic).encode(topic, data, wire);
    }

    private SerializationFormat formatFor(String topic) {
        return formats.get(eventRegistry.formatOrDefault(topic));
    }

    private static void put(Headers headers, String name, String value) {
        headers.remove(name);
        headers.add(name, value.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * The event registry of this serializer.
     *
     * @return the registry
     */
    public EventRegistry eventRegistry() {
        return eventRegistry;
    }

    /**
     * The format beans of this serializer.
     *
     * @return the formats
     */
    public SerializationFormats formats() {
        return formats;
    }

    /**
     * Adapts this serializer to another value type.
     *
     * @param <T> the value type
     * @return this serializer
     */
    @SuppressWarnings("unchecked")
    public <T> Serializer<T> adapt() {
        return (Serializer<T>) this;
    }
}
