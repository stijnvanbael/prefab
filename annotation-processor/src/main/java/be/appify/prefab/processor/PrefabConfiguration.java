package be.appify.prefab.processor;

import be.appify.prefab.core.api.PrefabInternal;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Reads annotation-processor options and exposes typed configuration queries.
 */
@PrefabInternal
public final class PrefabConfiguration {
    public static final String OBSERVATIONS_ENABLED_OPTION = "prefab.observations.enabled";

    private static final String PLUGIN_OPTION_PREFIX = "prefab.plugin.";
    private static final String ENABLED_OPTION_SUFFIX = ".enabled";

    private final Map<String, String> options;
    private final boolean observationApiAvailable;

    /**
     * Creates a configuration from the compiler options.
     *
     * @param options                  the annotation-processor options passed to the compiler
     * @param observationApiAvailable whether Micrometer's {@code ObservationRegistry} is on the compile classpath
     */
    public PrefabConfiguration(Map<String, String> options, boolean observationApiAvailable) {
        this.options = Map.copyOf(options);
        this.observationApiAvailable = observationApiAvailable;
    }

    /**
     * Returns whether a plugin is enabled by project-wide compiler options.
     *
     * <p>Supported aliases (first match wins):
     * <ul>
     *   <li>{@code prefab.plugin.<fully-qualified-class>.enabled}</li>
     *   <li>{@code prefab.plugin.<simple-class>.enabled}</li>
     *   <li>{@code prefab.plugin.<simple-class-without-plugin-suffix-lowercase>.enabled}</li>
     *   <li>{@code prefab.plugin.<last-package-segment-lowercase>.enabled}</li>
     * </ul>
     */
    public boolean isPluginEnabled(Class<?> pluginClass) {
        return pluginOptionKeys(pluginClass).stream()
                .map(options::get)
                .filter(value -> value != null && !value.isBlank())
                .findFirst()
                .map(PrefabConfiguration::asBoolean)
                .orElse(true);
    }

    /**
     * Returns whether generated service and event-consumer observations are enabled.
     *
     * <p>Observations are on when Micrometer's {@code ObservationRegistry} is on the compile classpath, so a
     * Spring Boot application gets them without any setup; {@code -Aprefab.observations.enabled=false} turns them off
     * and {@code =true} turns them on even when the classpath check cannot see Micrometer.
     */
    public boolean observationsEnabled() {
        var value = options.get(OBSERVATIONS_ENABLED_OPTION);
        if (value == null || value.isBlank()) {
            return observationApiAvailable;
        }
        return Boolean.parseBoolean(value.strip());
    }

    private static List<String> pluginOptionKeys(Class<?> pluginClass) {
        var simpleName = pluginClass.getSimpleName();
        var normalizedSimpleName = normalizePluginId(simpleName);
        var packageName = pluginClass.getPackageName();
        var packageSegment = packageName.substring(packageName.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        return List.of(
                optionKey(pluginClass.getName()),
                optionKey(simpleName),
                optionKey(normalizedSimpleName),
                optionKey(packageSegment)
        );
    }

    private static String optionKey(String pluginId) {
        return PLUGIN_OPTION_PREFIX + pluginId + ENABLED_OPTION_SUFFIX;
    }

    private static String normalizePluginId(String pluginSimpleName) {
        var withoutSuffix = pluginSimpleName.endsWith("Plugin")
                ? pluginSimpleName.substring(0, pluginSimpleName.length() - "Plugin".length())
                : pluginSimpleName;
        return withoutSuffix.toLowerCase(Locale.ROOT);
    }

    private static boolean asBoolean(String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "true", "1", "yes", "y", "on" -> true;
            case "false", "0", "no", "n", "off" -> false;
            default -> true;
        };
    }
}
