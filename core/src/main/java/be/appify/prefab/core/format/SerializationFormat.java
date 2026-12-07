package be.appify.prefab.core.format;

import be.appify.prefab.core.api.CallOnly;
import be.appify.prefab.core.api.Implementable;
import be.appify.prefab.core.api.PrefabApi;
import be.appify.prefab.core.domain.EventType;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import tools.jackson.databind.JsonNode;

/**
 * The runtime half of a serialization format (decision-015). A format turns event payloads into bytes and back; the
 * transports (Kafka, Pub/Sub, SNS/SQS, the in-memory bus and Prefab Streams) never look at what the bytes are.
 *
 * <p>Every implementation is a Spring bean, one per class, and is selected per event with
 * {@code @Event(format = ...)}. A format module also ships a compile-time {@code SerializationFormatPlugin} that
 * generates what the format needs from the event types. Transports keep type identity, version headers and generic
 * binding identity as transport metadata; schema identity is the responsibility of the format.
 */
@PrefabApi
@Implementable
public interface SerializationFormat {

    /** The header or attribute in which transports stamp {@link #contentType()}. */
    String CONTENT_TYPE_HEADER = "prefab-content-type";

    /**
     * The media type that transports stamp in {@code prefab-content-type}.
     *
     * @return the content type
     */
    String contentType();

    /**
     * Whether payloads are binary, so that text-only transports must base64-encode them.
     *
     * @return {@code true} for binary payloads
     */
    boolean binary();

    /**
     * The finest unit of time that survives an encode and decode round trip of {@code Instant}, {@code LocalDateTime}
     * and the other temporal values of an event. A format that stores timestamps with less than nanosecond precision
     * (Avro {@code timestamp-millis}, for example) returns that unit, so that generated Object Mothers only produce
     * values the format can carry and generated conformance tests compare at exactly this precision.
     *
     * <p>Overriding this method only declares the precision; it does not truncate anything at runtime. A format
     * module's {@code SerializationFormatPlugin} must declare the same unit, because the annotation processor cannot
     * instantiate the runtime format.
     *
     * @return {@link ChronoUnit#NANOS} (lossless) by default
     */
    default ChronoUnit temporalPrecision() {
        return ChronoUnit.NANOS;
    }

    /**
     * Called once by a transport when it is constructed, so that a misconfigured format fails at startup instead of
     * on the first message.
     *
     * @param wire the transport that is going to use the format
     */
    default void prepare(Wire wire) {
    }

    /**
     * Encodes a publication.
     *
     * @param context the publication and what the transport knows about it
     * @return the payload and format metadata entries
     */
    Encoded encode(EncodeContext context);

    /**
     * Reads a payload. The result gives access to the value and, for event migrations, to the payload as a tree.
     *
     * @param context the payload and what the transport knows about it
     * @return the payload
     */
    Payload read(DecodeContext context);

    /**
     * Decodes a payload into its value.
     *
     * @param context the payload and what the transport knows about it
     * @return the decoded value
     */
    default Object decode(DecodeContext context) {
        return read(context).value();
    }

    /**
     * Decodes a payload into a tree, so that event migrations can run on it.
     *
     * @param context the payload and what the transport knows about it
     * @return the payload as a tree
     */
    default JsonNode decodeTree(DecodeContext context) {
        return read(context).tree();
    }

    /**
     * Encodes a Prefab Streams key.
     *
     * @param context the key and what the transport knows about it
     * @return the bytes
     */
    byte[] encodeKey(EncodeKeyContext context);

    /**
     * Decodes a Prefab Streams key.
     *
     * @param context the bytes and what the transport knows about them
     * @param <K>     the key type
     * @return the key
     */
    <K> K decodeKey(DecodeKeyContext<K> context);

    /**
     * An encoded value.
     *
     * @param payload  the bytes
     * @param metadata format metadata entries, such as a schema id, that the transport passes through unchanged
     */
    record Encoded(byte[] payload, Map<String, String> metadata) {
        /** Copies the metadata. */
        public Encoded {
            metadata = Map.copyOf(metadata);
        }

        /**
         * An encoded value without format metadata.
         *
         * @param payload the bytes
         * @return the encoded value
         */
        public static Encoded of(byte[] payload) {
            return new Encoded(payload, Map.of());
        }
    }

    /**
     * What a transport knows about a publication it wants encoded. Like {@link DecodeContext}, a context is created
     * by transports and read by formats, so that it can gain components in a minor release.
     *
     * @param topic       the destination topic
     * @param publication the event, or a {@link be.appify.prefab.core.domain.TypedEvent} for a generic binding
     * @param wire        the transport the payload travels on
     */
    record EncodeContext(String topic, Object publication, Wire wire) {
    }

    /**
     * What a Prefab Streams transport knows about a key it wants encoded.
     *
     * @param topic the topic the key belongs to
     * @param key   the key
     * @param wire  the transport the key travels on
     */
    record EncodeKeyContext(String topic, Object key, Wire wire) {
    }

    /**
     * What a Prefab Streams transport knows about a key it wants decoded.
     *
     * @param topic   the topic the key belongs to
     * @param bytes   the bytes
     * @param keyType the type of the key
     * @param wire    the transport the key travels on
     * @param <K>     the key type
     */
    record DecodeKeyContext<K>(String topic, byte[] bytes, Class<K> keyType, Wire wire) {
    }

    /**
     * What a transport knows about a payload it wants decoded.
     *
     * @param topic    the source topic
     * @param payload  the bytes
     * @param metadata transport-neutral metadata (headers, attributes), including format metadata
     * @param typeHint the class name the transport carried, if any
     * @param target   the type to decode into, resolved by the transport from its type identity
     * @param wire     the transport the payload arrived on
     */
    record DecodeContext(
            String topic,
            byte[] payload,
            Map<String, String> metadata,
            Optional<String> typeHint,
            Target target,
            Wire wire
    ) {
        /** Copies the metadata. */
        public DecodeContext {
            metadata = Map.copyOf(metadata);
        }
    }

    /**
     * The type a payload is decoded into: a plain event class, or a concrete binding of a generic event.
     * A format whose payload identifies its own type (an Avro schema name) may decode into another class, as long as
     * it is assignable to {@link #type()}.
     */
    @CallOnly
    sealed interface Target {

        /**
         * The class the transport expects.
         *
         * @return the class
         */
        Class<?> type();

        /**
         * A target for a plain event class.
         *
         * @param type the class
         * @return the target
         */
        static Target of(Class<?> type) {
            return new ForClass(type);
        }

        /**
         * A target for a concrete binding of a generic event.
         *
         * @param binding the binding
         * @return the target
         */
        static Target of(EventType<?> binding) {
            return new ForBinding(binding);
        }

        /**
         * A plain event class.
         *
         * @param type the class
         */
        record ForClass(Class<?> type) implements Target {
        }

        /**
         * A concrete binding of a generic event.
         *
         * @param binding the binding
         */
        record ForBinding(EventType<?> binding) implements Target {
            @Override
            public Class<?> type() {
                return binding.rawType();
            }
        }
    }

    /** A payload that has been read, but not necessarily bound yet. */
    @Implementable
    interface Payload {

        /**
         * What the payload decodes into. This is the target of the context, unless the payload identifies its own
         * type.
         *
         * @return the resolved target
         */
        Target target();

        /**
         * Binds the payload to its target.
         *
         * @return the value
         */
        Object value();

        /**
         * The payload as a tree, so that an event migration can run on it.
         *
         * @return the tree
         */
        JsonNode tree();
    }

    /**
     * The format of an event that does not select one. {@code @Event(format)} defaults to this sentinel and the
     * processor resolves the real format at compile time. It is never registered as a bean and never encodes.
     */
    final class Unspecified implements SerializationFormat {

        private Unspecified() {
        }

        @Override
        public String contentType() {
            throw unsupported();
        }

        @Override
        public boolean binary() {
            throw unsupported();
        }

        @Override
        public Encoded encode(EncodeContext context) {
            throw unsupported();
        }

        @Override
        public Payload read(DecodeContext context) {
            throw unsupported();
        }

        @Override
        public byte[] encodeKey(EncodeKeyContext context) {
            throw unsupported();
        }

        @Override
        public <K> K decodeKey(DecodeKeyContext<K> context) {
            throw unsupported();
        }

        private static UnsupportedOperationException unsupported() {
            return new UnsupportedOperationException(
                    "SerializationFormat.Unspecified is a sentinel; the annotation processor resolves the format");
        }
    }
}
