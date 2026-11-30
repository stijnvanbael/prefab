package be.appify.prefab.thymeleaf;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.core.io.support.ResourcePatternResolver;

/**
 * Resolves screen fragments and field widgets explicitly across application, theme and built-in resources.
 */
public final class TemplateOverrides {
    private static final String APP_PREFIX = "classpath:/templates/";
    private static final String DEFAULT_PREFIX = "classpath:/META-INF/prefab/thymeleaf/templates/";
    private static final Map<String, Set<String>> FRAGMENTS = Map.of(
            "list", Set.of("heading", "filters", "table", "pagination"),
            "detail", Set.of("heading", "actions", "fields", "children"),
            "form", Set.of("heading", "errors", "fields", "actions"),
            "confirm", Set.of("heading", "message", "actions"));

    private final ResourceLoader resources;
    private final List<String> locations;

    /** Creates the resolver for application templates only. */
    public TemplateOverrides(ResourceLoader resources) {
        this(resources, List.of(APP_PREFIX));
    }

    /**
     * Creates the resolver for application templates and the selected theme.
     *
     * @param resources resource loader
     * @param locations application then selected theme template locations
     */
    public TemplateOverrides(ResourceLoader resources, List<String> locations) {
        this.resources = resources;
        this.locations = List.copyOf(locations);
    }

    /**
     * Resolves a screen-specific named fragment, falling back to its shared Prefab template.
     *
     * @param screen fully qualified aggregate or view name
     * @param kind screen kind
     * @param fragment stable fragment id
     * @param fallback shared fallback template
     * @return logical Thymeleaf template name
     */
    public String fragment(String screen, String kind, String fragment, String fallback) {
        var candidate = "prefab/fragments/screens/" + screen + "/" + kind + "/" + fragment;
        return exists(candidate) ? candidate : fallback;
    }

    /**
     * Resolves a field/type widget, checking field widgets before type widgets within each precedence layer.
     *
     * @param screen fully qualified aggregate or view name
     * @param field field path; indexed list paths use {@code []}
     * @param javaType fully qualified Java type name
     * @param fallback shared widget template
     * @return logical Thymeleaf template name
     */
    public String widget(String screen, String field, String javaType, String fallback) {
        return resolve("widgets", screen, field, javaType, fallback);
    }

    /**
     * Resolves a field/type input widget, checking field widgets before type widgets within each layer.
     *
     * @param screen fully qualified aggregate or view name
     * @param field field path
     * @param javaType fully qualified raw Java type name
     * @param fallback shared input template
     * @return logical Thymeleaf template name
     */
    public String input(String screen, String field, String javaType, String fallback) {
        return resolve("inputs", screen, field, javaType, fallback);
    }

    private String resolve(String category, String screen, String field, String javaType, String fallback) {
        var fieldPath = "prefab/" + category + "/fields/" + screen + "/" + canonicalPath(field);
        var typePath = "prefab/" + category + "/types/" + javaType;
        for (var location : locations) {
            if (exists(location, fieldPath)) {
                return fieldPath;
            }
            if (exists(location, typePath)) {
                return typePath;
            }
        }
        return fallback;
    }

    /**
     * Validates application and selected-theme overrides against generated screen metadata.
     *
     * @param manifests generated screen manifests
     */
    public void validate(Iterable<ScreenTemplateManifest> manifests) {
        var screens = new HashSet<String>();
        var fields = new HashSet<String>();
        var types = new HashSet<String>();
        for (var manifest : manifests) {
            for (var kind : manifest.kinds()) {
                screens.add("prefab/screens/" + manifest.screen() + "/" + kind + ".html");
                for (var fragment : FRAGMENTS.getOrDefault(kind, Set.of())) {
                    screens.add("prefab/fragments/screens/" + manifest.screen() + "/" + kind + "/" + fragment + ".html");
                }
            }
            for (var entry : manifest.fields().entrySet()) {
                fields.add("prefab/widgets/fields/" + manifest.screen() + "/" + canonicalPath(entry.getKey()) + ".html");
                types.add("prefab/widgets/types/" + entry.getValue() + ".html");
                fields.add("prefab/inputs/fields/" + manifest.screen() + "/" + canonicalPath(entry.getKey()) + ".html");
                types.add("prefab/inputs/types/" + entry.getValue() + ".html");
            }
        }
        Set.of("list", "detail", "form", "confirm").forEach(kind ->
                screens.add("prefab/screens/" + kind + ".html"));
        screens.add("prefab/screens/landing.html");
        screens.add("prefab/screens/error.html");
        Set.of("binary", "boolean", "date-time", "enum", "number", "object", "reference", "text", "value")
                .forEach(widget -> types.add("prefab/widgets/" + widget + ".html"));
        Set.of("binary", "boolean", "date-time", "date", "enum", "group", "list", "number", "reference", "text", "time")
                .forEach(widget -> types.add("prefab/inputs/" + widget + ".html"));

        var allowed = new HashSet<String>();
        allowed.addAll(screens);
        allowed.addAll(fields);
        allowed.addAll(types);
        var stale = new ArrayList<String>();
        for (var location : locations) {
            for (var path : paths(location)) {
                if (isOverridePath(path) && !allowed.contains(path)) {
                    stale.add(path);
                }
            }
        }
        if (!stale.isEmpty()) {
            stale.sort(String::compareTo);
            throw new IllegalStateException("Unknown or stale Prefab Thymeleaf template overrides: "
                    + String.join(", ", stale) + ". Check generated screens, fields and widget types.");
        }
    }

    private List<String> paths(String location) {
        if (!(resources instanceof ResourcePatternResolver resolver)) {
            throw new IllegalStateException("Cannot validate Prefab Thymeleaf overrides in " + location
                    + ": the resource loader does not support resource patterns");
        }
        try {
            var pattern = location.replaceFirst("^classpath:", "classpath*:") + "prefab/**/*.html";
            var result = new ArrayList<String>();
            for (var resource : resolver.getResources(pattern)) {
                resourcePath(resource).ifPresent(result::add);
            }
            return result;
        } catch (IOException e) {
            throw new IllegalStateException("Could not inspect Prefab Thymeleaf template overrides in " + location, e);
        }
    }

    private static java.util.Optional<String> resourcePath(Resource resource) throws IOException {
        var url = URLDecoder.decode(resource.getURL().toExternalForm(), StandardCharsets.UTF_8);
        var marker = "/templates/";
        var index = url.lastIndexOf(marker);
        if (index < 0) {
            return java.util.Optional.empty();
        }
        var path = url.substring(index + marker.length());
        return path.startsWith("prefab/") ? java.util.Optional.of(path) : java.util.Optional.empty();
    }

    private static boolean isOverridePath(String path) {
        if (path.startsWith("prefab/screens/")) {
            return true;
        }
        return path.startsWith("prefab/fragments/screens/")
                || path.startsWith("prefab/widgets/fields/")
                || path.startsWith("prefab/widgets/types/")
                || path.startsWith("prefab/inputs/fields/")
                || path.startsWith("prefab/inputs/types/");
    }

    private boolean exists(String name) {
        for (var location : locations) {
            if (exists(location, name)) {
                return true;
            }
        }
        return false;
    }

    private boolean exists(String location, String name) {
        return resources.getResource(location + name + ".html").exists();
    }

    private static String canonicalPath(String path) {
        return path.replaceAll("\\[\\d+]", "[]");
    }
}
