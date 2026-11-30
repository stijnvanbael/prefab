package be.appify.prefab.streams.kafka;

import be.appify.prefab.streams.tracing.MessageTracing;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import org.apache.kafka.common.serialization.Deserializer;
import org.apache.kafka.common.serialization.Serde;
import org.apache.kafka.common.serialization.Serializer;

/**
 * Serialization of state that may contain tracing information.
 *
 * <p>Envelope layout: {@code 0xFF 'P' 'T' version, int originsLength, origins (UTF-8, comma-separated), payload}.
 * Readers tell enveloped bytes from plain bytes by the marker. That is safe for JSON, string and Confluent Avro
 * payloads, which can never start with {@code 0xFF}, and it does not depend on the format of the payload: a writer
 * that is about to write plain bytes that do start with the marker (a custom format may produce any bytes) wraps them
 * in an envelope without origins instead. Every byte sequence this serde writes that starts with the marker is
 * therefore an envelope. Readers are always tolerant; the envelope with origins is only written when tracing is
 * enabled.
 */
final class TracedValueSerde {
    private static final byte[] MAGIC = {(byte) 0xFF, 'P', 'T', 1};

    private TracedValueSerde() {
    }

    /** Serde that writes the envelope and reads both enveloped and legacy bytes. */
    static <V> Serde<TracedValue<V>> writing(Serde<V> inner) {
        Serializer<TracedValue<V>> serializer = (topic, traced) ->
                traced == null ? null : envelope(traced.origins(), inner.serializer().serialize(topic, traced.value()));
        Deserializer<TracedValue<V>> deserializer = (topic, bytes) -> read(topic, bytes, inner.deserializer());
        return new SerdeAdapter<>(serializer, deserializer);
    }

    /**
     * Serde for state that carries no tracing information: writes plain bytes, strips an envelope if present. Plain
     * bytes that happen to start with the marker are written in an envelope without origins, so that they cannot be
     * mistaken for one.
     */
    static <V> Serde<V> tolerant(Serde<V> inner) {
        Serializer<V> serializer = (topic, value) -> escapeMarker(inner.serializer().serialize(topic, value));
        Deserializer<V> deserializer = (topic, bytes) -> {
            if (bytes == null) {
                return null;
            }
            return inner.deserializer().deserialize(topic, hasEnvelope(bytes) ? payload(bytes) : bytes);
        };
        return new SerdeAdapter<>(serializer, deserializer);
    }

    private static <V> TracedValue<V> read(String topic, byte[] bytes, Deserializer<V> inner) {
        if (bytes == null) {
            return null;
        }
        if (!hasEnvelope(bytes)) {
            return new TracedValue<>(inner.deserialize(topic, bytes), List.of());
        }
        var buffer = ByteBuffer.wrap(bytes, MAGIC.length, bytes.length - MAGIC.length);
        var origins = new byte[buffer.getInt()];
        buffer.get(origins);
        var payload = new byte[buffer.remaining()];
        buffer.get(payload);
        return new TracedValue<>(
                inner.deserialize(topic, payload),
                MessageTracing.decode(new String(origins, StandardCharsets.UTF_8)));
    }

    private static byte[] escapeMarker(byte[] payload) {
        return payload != null && startsWithMarker(payload) ? envelope(List.of(), payload) : payload;
    }

    private static byte[] envelope(List<String> correlationIds, byte[] payload) {
        var origins = MessageTracing.encode(correlationIds).getBytes(StandardCharsets.UTF_8);
        return ByteBuffer.allocate(MAGIC.length + Integer.BYTES + origins.length + payload.length)
                .put(MAGIC)
                .putInt(origins.length)
                .put(origins)
                .put(payload)
                .array();
    }

    private static byte[] payload(byte[] bytes) {
        var origins = ByteBuffer.wrap(bytes, MAGIC.length, Integer.BYTES).getInt();
        return Arrays.copyOfRange(bytes, MAGIC.length + Integer.BYTES + origins, bytes.length);
    }

    private static boolean hasEnvelope(byte[] bytes) {
        return bytes.length >= MAGIC.length + Integer.BYTES && startsWithMarker(bytes);
    }

    private static boolean startsWithMarker(byte[] bytes) {
        return bytes.length >= MAGIC.length && Arrays.equals(bytes, 0, MAGIC.length, MAGIC, 0, MAGIC.length);
    }
}
