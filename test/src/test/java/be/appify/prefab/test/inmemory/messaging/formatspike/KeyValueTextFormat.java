package be.appify.prefab.test.inmemory.messaging.formatspike;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * A deliberately trivial text format for the TASK-407 spike: one {@code name=value} line per record component, with
 * backslash and newline escaped. Only flat records of strings, numbers and booleans are supported, which stands in for
 * the compile-time validation a real format performs.
 */
final class KeyValueTextFormat implements SerializationFormat {
    static final String CONTENT_TYPE = "text/x-prefab-key-value";

    private final JsonMapper mapper;

    KeyValueTextFormat(JsonMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public String contentType() {
        return CONTENT_TYPE;
    }

    @Override
    public boolean binary() {
        return false;
    }

    @Override
    public Encoded encode(String topic, Object value) {
        var text = new StringBuilder();
        for (var component : recordComponents(value.getClass())) {
            var fieldValue = read(component, value);
            if (fieldValue != null) {
                text.append(component.getName()).append('=').append(escape(fieldValue.toString())).append('\n');
            }
        }
        return new Encoded(text.toString().getBytes(StandardCharsets.UTF_8), Map.of());
    }

    @Override
    public Object decode(DecodeContext context) {
        var fields = parse(context.payload());
        var components = recordComponents(context.target());
        var arguments = Arrays.stream(components)
                .map(component -> convert(fields.get(component.getName()), component.getType()))
                .toArray();
        var types = Arrays.stream(components).map(RecordComponent::getType).toArray(Class<?>[]::new);
        try {
            return context.target().getDeclaredConstructor(types).newInstance(arguments);
        } catch (ReflectiveOperationException e) {
            throw new IllegalArgumentException("Cannot construct " + context.target().getName(), e);
        }
    }

    @Override
    public JsonNode decodeTree(DecodeContext context) {
        var node = mapper.createObjectNode();
        parse(context.payload()).forEach(node::put);
        return node;
    }

    private static RecordComponent[] recordComponents(Class<?> type) {
        if (!type.isRecord()) {
            throw new IllegalArgumentException("Key-value text format supports records only: " + type.getName());
        }
        return type.getRecordComponents();
    }

    private static Object read(RecordComponent component, Object value) {
        try {
            return component.getAccessor().invoke(value);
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
