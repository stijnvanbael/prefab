package be.appify.prefab.streams.testformat;

import be.appify.prefab.core.domain.TypedEvent;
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
 * A deliberately trivial format that Prefab knows nothing about, used to prove that Prefab Streams needs no
 * format-specific code: one {@code name=value} line per component of a flat record. Keys are their text.
 *
 * <p>Registered in {@code META-INF/services/be.appify.prefab.core.format.SerializationFormat}, so that the topology
 * test harness knows it.
 */
public final class TextRecordFormat implements SerializationFormat {
    /** The media type of the format. */
    public static final String CONTENT_TYPE = "text/x-prefab-text-record";

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Override
    public String contentType() {
        return CONTENT_TYPE;
    }

    @Override
    public boolean binary() {
        return false;
    }

    @Override
    public Encoded encode(String topic, Object publication, Wire wire) {
        var value = publication instanceof TypedEvent<?> typed ? typed.value() : publication;
        var text = new StringBuilder();
        for (var component : components(value.getClass())) {
            text.append(component.getName()).append('=').append(read(component, value)).append('\n');
        }
        return Encoded.of(text.toString().getBytes(StandardCharsets.UTF_8));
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
                return bind(context.target().type(), context.payload());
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

    private static Object bind(Class<?> type, byte[] payload) {
        var fields = parse(payload);
        var components = components(type);
        var arguments = Arrays.stream(components)
                .map(component -> convert(fields.get(component.getName()), component.getType()))
                .toArray();
        var types = Arrays.stream(components).map(RecordComponent::getType).toArray(Class<?>[]::new);
        try {
            var constructor = type.getDeclaredConstructor(types);
            constructor.setAccessible(true);
            return constructor.newInstance(arguments);
        } catch (ReflectiveOperationException e) {
            throw new IllegalArgumentException("Cannot construct " + type.getName(), e);
        }
    }

    private static RecordComponent[] components(Class<?> type) {
        if (!type.isRecord()) {
            throw new IllegalArgumentException("The text record format supports records only: " + type.getName());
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
                    fields.put(line.substring(0, separator), line.substring(separator + 1));
                });
        return fields;
    }

    private static Object convert(String text, Class<?> type) {
        if (type == String.class) {
            return text;
        }
        if (type == int.class || type == Integer.class) {
            return Integer.valueOf(text);
        }
        if (type == long.class || type == Long.class) {
            return Long.valueOf(text);
        }
        throw new IllegalArgumentException("Unsupported field type for the text record format: " + type.getName());
    }
}
