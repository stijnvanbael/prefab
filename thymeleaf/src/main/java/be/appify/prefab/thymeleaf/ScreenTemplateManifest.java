package be.appify.prefab.thymeleaf;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * The generated template names supported by one aggregate or view.
 *
 * @param screen the fully qualified aggregate or view name
 * @param kinds  the generated screen kinds
 * @param fields the screen/form field paths and their raw Java types
 */
public record ScreenTemplateManifest(
        String screen,
        Set<String> kinds,
        Map<String, String> fields,
        Set<String> additionalMessageKeys
) {
    /** Copies the collections so the manifest stays immutable. */
    public ScreenTemplateManifest {
        kinds = Set.copyOf(kinds);
        fields = Map.copyOf(fields);
        additionalMessageKeys = Set.copyOf(additionalMessageKeys);
    }

    /** Compatibility constructor for callers without processor-provided message keys. */
    public ScreenTemplateManifest(String screen, Set<String> kinds, Map<String, String> fields) {
        this(screen, kinds, fields, Set.of());
    }

    /**
     * Builds a manifest from generated response-field metadata and operation request records.
     *
     * @param screen        the fully qualified aggregate or view name
     * @param kinds         the generated screen kinds
     * @param responseTypes response field paths and raw Java types
     * @param requests      request records used by generated forms
     * @return the manifest
     */
    public static ScreenTemplateManifest of(
            String screen,
            Set<String> kinds,
            Map<String, String> responseTypes,
            Class<?>... requests
    ) {
        var fields = new LinkedHashMap<>(responseTypes);
        for (var request : requests) {
            if (request.isRecord()) {
                components(request, "", fields, new LinkedHashSet<>());
            }
        }
        return new ScreenTemplateManifest(screen, kinds, fields, Set.of());
    }

    /**
     * The message keys that can be derived from this screen's fields, including enum choices.
     *
     * @return the expected label and enum message keys
     */
    public Set<String> messageKeys() {
        var keys = new LinkedHashSet<String>();
        keys.addAll(additionalMessageKeys);
        keys.add("prefab.%s.title".formatted(screen));
        fields.forEach((path, typeName) -> {
            keys.add("prefab.%s.%s.label".formatted(screen, path));
            if (typeName.equals("boolean") || typeName.equals(Boolean.class.getCanonicalName())) {
                keys.add("prefab.boolean.true");
                keys.add("prefab.boolean.false");
            }
            enumClass(typeName).ifPresent(type -> {
                for (var constant : type.getEnumConstants()) {
                    var value = ((Enum<?>) constant).name();
                    keys.add("prefab.enum.%s.%s.label".formatted(type.getCanonicalName(), value));
                }
            });
        });
        return Set.copyOf(keys);
    }

    /** Adds message keys that cannot be derived from Java field types, such as documented help text. */
    public ScreenTemplateManifest withMessageKeys(Set<String> messageKeys) {
        var all = new LinkedHashSet<>(additionalMessageKeys);
        all.addAll(messageKeys);
        return new ScreenTemplateManifest(screen, kinds, fields, all);
    }

    private static java.util.Optional<Class<?>> enumClass(String typeName) {
        if (typeName.endsWith("[]") || Set.of("boolean", "byte", "short", "int", "long", "float", "double", "char")
                .contains(typeName)) {
            return java.util.Optional.empty();
        }
        var binaryName = typeName;
        while (true) {
            try {
                var type = Class.forName(binaryName);
                return type.isEnum() ? java.util.Optional.of(type) : java.util.Optional.empty();
            } catch (ClassNotFoundException exception) {
                var lastDot = binaryName.lastIndexOf('.');
                if (lastDot < 0) {
                    throw new IllegalStateException("Cannot inspect screen field type " + typeName, exception);
                }
                binaryName = binaryName.substring(0, lastDot) + "$" + binaryName.substring(lastDot + 1);
            }
        }
    }

    private static void components(
            Class<?> record,
            String prefix,
            Map<String, String> fields,
            Set<Class<?>> ancestors
    ) {
        if (!ancestors.add(record)) {
            return;
        }
        for (var component : record.getRecordComponents()) {
            var path = prefix.isEmpty() ? component.getName() : prefix + "." + component.getName();
            var type = rawName(component.getGenericType());
            fields.putIfAbsent(path, type);
            var nested = rawClass(component.getGenericType());
            if (nested != null && nested.isRecord()) {
                components(nested, path, fields, new LinkedHashSet<>(ancestors));
            } else if (component.getGenericType() instanceof ParameterizedType parameterized
                    && parameterized.getActualTypeArguments().length == 1) {
                var element = rawClass(parameterized.getActualTypeArguments()[0]);
                if (element != null && element.isRecord()) {
                    components(element, path + "[]", fields, new LinkedHashSet<>(ancestors));
                }
            }
        }
    }

    private static String rawName(Type type) {
        var raw = rawClass(type);
        return raw == null ? type.getTypeName() : raw.getCanonicalName();
    }

    private static Class<?> rawClass(Type type) {
        if (type instanceof Class<?> clazz) {
            return clazz;
        }
        return type instanceof ParameterizedType parameterized
                && parameterized.getRawType() instanceof Class<?> clazz ? clazz : null;
    }
}
