package be.appify.prefab.streams.engine;

import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.core.format.StreamStates;
import be.appify.prefab.core.format.Wire;
import be.appify.prefab.streams.StreamKeyEncoding;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.DefaultTyping;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Default codec: JSON with the concrete class name next to each value, so values are restored with their original
 * type. Keys use {@link StreamKeyEncoding}.
 *
 * <p>State types that select a format with {@code @StreamState(format = ...)} are written by that format instead and
 * stored as a small JSON envelope that names the type, the format and the payload (base64). The envelope names the
 * format, so a stored value is read with the format it was written with. Outbox messages are always JSON, whatever the
 * format of their values.
 */
public final class JsonStreamStateCodec implements StreamStateCodec {
    private static final String TYPE = "type";
    private static final String VALUE = "value";
    private static final String ENCODING = "encoding";
    private static final String NESTED_TYPES = "nested-types-v1";
    private static final String FORMAT_ENCODING = "format-v1";
    private static final String FORMAT = "format";
    private static final String PAYLOAD = "payload";

    private final JsonMapper mapper = JsonMapper.builder().findAndAddModules().build();
    private final JsonMapper stateMapper = JsonMapper.builder().findAndAddModules()
            .activateDefaultTypingAsProperty(
                    BasicPolymorphicTypeValidator.builder().allowIfBaseType(Object.class).build(),
                    DefaultTyping.OBJECT_AND_NON_CONCRETE, "@prefab-type")
            .build();
    private final Map<Class<?>, StreamKeyEncoding<?>> keyEncodings = new ConcurrentHashMap<>();
    private final SerializationFormats formats;

    /** Creates a codec that stores all state as JSON, ignoring {@code @StreamState}. */
    public JsonStreamStateCodec() {
        this(null);
    }

    /**
     * Creates a codec that honours {@code @StreamState(format = ...)}.
     *
     * @param formats the format beans of the application
     */
    public JsonStreamStateCodec(SerializationFormats formats) {
        this.formats = formats;
    }

    @Override
    public byte[] encodeValue(Object value) {
        var format = value == null || formats == null ? Optional.<Class<? extends SerializationFormat>>empty()
                : StreamStates.formatOf(value.getClass());
        return mapper.writeValueAsBytes(format.map(selected -> formatted(value, selected)).orElseGet(() -> typed(value)));
    }

    @Override
    public Object decodeValue(byte[] bytes) {
        return untyped(mapper.readTree(bytes));
    }

    @Override
    @SuppressWarnings("unchecked")
    public byte[] encodeKey(Object key) {
        var encoding = (StreamKeyEncoding<Object>) keyEncodings.computeIfAbsent(
                key.getClass(), type -> new StreamKeyEncoding<>(type));
        return encoding.encode(key);
    }

    @Override
    public byte[] encodeMessage(StreamMessage message) {
        var node = mapper.createObjectNode();
        node.put("messageId", message.messageId());
        node.set("key", typed(message.key()));
        node.set("value", typed(message.value()));
        node.set("headers", mapper.valueToTree(new LinkedHashMap<>(message.headers())));
        node.put("eventTime", message.eventTime().toString());
        return mapper.writeValueAsBytes(node);
    }

    @Override
    @SuppressWarnings("unchecked")
    public StreamMessage decodeMessage(byte[] bytes) {
        var node = mapper.readTree(bytes);
        return new StreamMessage(
                node.get("messageId").asString(),
                untyped(node.get("key")),
                untyped(node.get("value")),
                mapper.treeToValue(node.get("headers"), Map.class),
                Instant.parse(node.get("eventTime").asString()));
    }

    private JsonNode typed(Object value) {
        if (value == null) {
            return mapper.nullNode();
        }
        ObjectNode node = mapper.createObjectNode();
        node.put(TYPE, value.getClass().getName());
        node.put(ENCODING, NESTED_TYPES);
        node.set(VALUE, stateMapper.valueToTree(value));
        return node;
    }

    private JsonNode formatted(Object value, Class<? extends SerializationFormat> format) {
        var type = value.getClass();
        var encoded = formats.get(format).encode(new SerializationFormat.EncodeContext(type.getName(), value, Wire.state()));
        ObjectNode node = mapper.createObjectNode();
        node.put(TYPE, type.getName());
        node.put(ENCODING, FORMAT_ENCODING);
        node.put(FORMAT, format.getName());
        node.put(PAYLOAD, Base64.getEncoder().encodeToString(encoded.payload()));
        return node;
    }

    private Object untyped(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        var typeName = node.get(TYPE).asString();
        var encoding = node.path(ENCODING).asString();
        if (FORMAT_ENCODING.equals(encoding)) {
            return fromFormat(typeName, node);
        }
        if (!encoding.isEmpty() && !NESTED_TYPES.equals(encoding)) {
            throw new IllegalStateException("Unknown stream state encoding " + encoding);
        }
        try {
            var type = Class.forName(typeName, true, Thread.currentThread().getContextClassLoader());
            return NESTED_TYPES.equals(encoding)
                    ? stateMapper.treeToValue(node.get(VALUE), type)
                    : mapper.treeToValue(node.get(VALUE), type);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("Stored stream state has unknown type " + typeName, e);
        }
    }

    private Object fromFormat(String typeName, JsonNode node) {
        if (formats == null) {
            throw new IllegalStateException(
                    "Stored stream state of %s was written with a serialization format, but this codec has none"
                            .formatted(typeName));
        }
        try {
            var type = Class.forName(typeName, true, Thread.currentThread().getContextClassLoader());
            var format = Class.forName(node.get(FORMAT).asString(), true,
                    Thread.currentThread().getContextClassLoader()).asSubclass(SerializationFormat.class);
            var context = new SerializationFormat.DecodeContext(type.getName(),
                    Base64.getDecoder().decode(node.get(PAYLOAD).asString()), Map.of(), Optional.empty(),
                    SerializationFormat.Target.of(type), Wire.state());
            return formats.get(format).decode(context);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("Stored stream state has unknown type or format for " + typeName, e);
        }
    }
}
