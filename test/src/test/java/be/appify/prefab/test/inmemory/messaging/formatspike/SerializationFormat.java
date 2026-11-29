package be.appify.prefab.test.inmemory.messaging.formatspike;

import java.util.Map;
import java.util.Optional;
import tools.jackson.databind.JsonNode;

/**
 * Draft of the runtime half of the serialization format contract (decision-015), written for the TASK-407 spike.
 * Throw-away: TASK-408 introduces the real interface in {@code prefab-core} and removes this package.
 */
interface SerializationFormat {

    /**
     * The media type transports stamp in {@code prefab-content-type}.
     *
     * @return the content type
     */
    String contentType();

    /**
     * Whether payloads are binary, so text-only transports must base64-encode them.
     *
     * @return {@code true} for binary payloads
     */
    boolean binary();

    /**
     * Encodes a value.
     *
     * @param topic the destination topic
     * @param value the value to encode
     * @return the payload and format metadata entries
     */
    Encoded encode(String topic, Object value);

    /**
     * Decodes a payload into its target type.
     *
     * @param context the payload and what the transport knows about it
     * @return the decoded value
     */
    Object decode(DecodeContext context);

    /**
     * Decodes a payload into a tree, so that event migrations can run on it.
     *
     * @param context the payload and what the transport knows about it
     * @return the payload as a tree
     */
    JsonNode decodeTree(DecodeContext context);

    /**
     * An encoded value.
     *
     * @param payload  the bytes
     * @param metadata format metadata entries, such as a schema id
     */
    record Encoded(byte[] payload, Map<String, String> metadata) {
        public Encoded {
            metadata = Map.copyOf(metadata);
        }
    }

    /**
     * A payload to decode.
     *
     * @param topic    the source topic
     * @param payload  the bytes
     * @param metadata transport-neutral metadata
     * @param typeHint the class name the transport carried, if any
     * @param target   the type to decode into
     */
    record DecodeContext(
            String topic,
            byte[] payload,
            Map<String, String> metadata,
            Optional<String> typeHint,
            Class<?> target
    ) {
        public DecodeContext {
            metadata = Map.copyOf(metadata);
        }
    }
}
