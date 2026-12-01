package be.appify.prefab.thymeleaf;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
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
public record ScreenTemplateManifest(String screen, Set<String> kinds, Map<String, String> fields) {
    /** Copies the collections so the manifest stays immutable. */
    public ScreenTemplateManifest {
        kinds = Set.copyOf(kinds);
        fields = Map.copyOf(fields);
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
        return new ScreenTemplateManifest(screen, kinds, fields);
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
