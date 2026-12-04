package be.appify.prefab.test.messaging;

import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.format.Wire;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * A deliberately trivial format that serves as the worked example of the extension point guide: one {@code name=value}
 * line per record component, with backslash and newline escaped. Only flat records of strings, numbers and booleans
 * are supported, which stands in for the compile-time validation of a real format.
 *
 * <p>It is binary or textual depending on how it is constructed, so that tests can exercise both the pass-through and
 * the base64 path of text-only transports.
 */
public final class KeyValueTextFormat implements SerializationFormat {
    /** The media type of the format. */
    public static final String CONTENT_TYPE = "text/x-prefab-key-value";
    /** The format metadata entry that carries the number of fields, to show that metadata is passed through. */
    public static final String FIELD_COUNT = "prefab-key-value-fields";

    private final JsonMapper mapper = JsonMapper.builder().build();
    private final boolean binary;

    /**
     * Constructs the format.
     *
     * @param binary what {@link #binary()} reports
     */
    public KeyValueTextFormat(boolean binary) {
        this.binary = binary;
    }

    @Override
    public String contentType() {
        return CONTENT_TYPE;
    }

    @Override
    public boolean binary() {
        return binary;
    }

    @Override
    public Encoded encode(String topic, Object publication, Wire wire) {
        var value = publication instanceof be.appify.prefab.core.domain.TypedEvent<?> typed ? typed.value() : publication;
        var text = new StringBuilder();
        var fields = 0;
        for (var component : recordComponents(value.getClass())) {
            var fieldValue = read(component, value);
            if (fieldValue != null) {
                text.append(component.getName()).append('=').append(escape(fieldValue.toString())).append('\n');
                fields++;
            }
        }
        return new Encoded(text.toString().getBytes(StandardCharsets.UTF_8), Map.of(FIELD_COUNT, "" + fields));
    }

    @Override
    public Payload read(DecodeContext context) {
        return new Payload() {
            @Override
            public Target target() {
                return context.target();
            }

            @Override
            public Object value() {
                return bind(context);
            }

            @Override
            public JsonNode tree() {
                var node = mapper.createObjectNode();
                parse(context.payload()).forEach(node::put);
                return node;
            }
        };
    }

    @Override
    public byte[] encodeKey(String topic, Object key, Wire wire) {
        return key.toString().getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public <K> K decodeKey(String topic, byte[] bytes, Class<K> keyType, Wire wire) {
        return keyType.cast(new String(bytes, StandardCharsets.UTF_8));
    }

    private static Object bind(DecodeContext context) {
        var type = context.target().type();
        var fields = parse(context.payload());
        var components = recordComponents(type);
        var arguments = Arrays.stream(components)
                .map(component -> convert(fields.get(component.getName()), component.getType()))
                .toArray();
        var types = Arrays.stream(components).map(RecordComponent::getType).toArray(Class<?>[]::new);
        try {
            return type.getDeclaredConstructor(types).newInstance(arguments);
        } catch (ReflectiveOperationException e) {
            throw new IllegalArgumentException("Cannot construct " + type.getName(), e);
        }
    }

    private static RecordComponent[] recordComponents(Class<?> type) {
        if (!type.isRecord()) {
            throw new IllegalArgumentException("Key-value text format supports records only: " + type.getName());
        }
        return type.getRecordComponents();
    }

    private static Object read(RecordComponent component, Object value) {
        try {
            var accessor = component.getAccessor();
            accessor.setAccessible(true);
            return accessor.invoke(value);
        } catch (IllegalAccessException | InvocationTargetException e) {
            throw new IllegalArgumentException("Cannot read " + component.getName(), e);
        }
    }

    private static Map<String, String> parse(byte[] payload) {
        var fields = new LinkedHashMap<String, String>();
        new String(payload, StandardCharsets.UTF_8).lines()
                .filter(line -> !line.isEmpty())
                .forEach(line -> {
                    var separator = line.indexOf('=');
                    if (separator < 1) {
                        throw new IllegalArgumentException("Malformed key-value line: " + line);
                    }
                    fields.put(line.substring(0, separator), unescape(line.substring(separator + 1)));
                });
        return fields;
    }

    private static Object convert(String text, Class<?> type) {
        if (text == null) {
            if (type.isPrimitive()) {
                throw new IllegalArgumentException("Missing value for primitive " + type.getName());
            }
            return null;
        }
        if (type == String.class) {
            return text;
        }
        if (type == int.class || type == Integer.class) {
            return Integer.valueOf(text);
        }
        if (type == long.class || type == Long.class) {
            return Long.valueOf(text);
        }
        if (type == boolean.class || type == Boolean.class) {
            return Boolean.valueOf(text);
        }
        throw new IllegalArgumentException("Unsupported field type for key-value text format: " + type.getName());
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\n", "\\n");
    }

    private static String unescape(String value) {
        var result = new StringBuilder(value.length());
        for (var i = 0; i < value.length(); i++) {
            var character = value.charAt(i);
            if (character == '\\' && i + 1 < value.length()) {
                var next = value.charAt(++i);
                result.append(next == 'n' ? '\n' : next);
            } else {
                result.append(character);
            }
        }
        return result.toString();
    }
}
