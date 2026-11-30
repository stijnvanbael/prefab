package be.appify.prefab.thymeleaf;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.core.io.support.ResourcePatternResolver;

/**
 * The theme of the Thymeleaf frontend (decision-017). A theme is a directory {@code META-INF/prefab/themes/<id>/} on the
 * classpath, usually in its own jar, with a {@code theme.properties} descriptor and optionally {@code templates/prefab/**}
 * and {@code static/**}. Exactly one theme is selected with {@code prefab.thymeleaf.theme}; its static files are served at
 * {@value #URL_PREFIX} and its templates sit between the application's and Prefab's own in the resolution order.
 *
 * <p>Descriptor keys: {@code name}, {@code description} and {@code stylesheets}, a comma-separated list of files under
 * {@code static/} to link after Prefab's tokens and components.
 */
public final class PrefabThemes {
    /** The id of the theme that ships with Prefab. */
    public static final String DEFAULT_ID = "default";
    /** The URL path under which the static files of the application, the selected theme and Prefab are served. */
    public static final String URL_PREFIX = "/prefab/theme/";

    static final String LOCATION = "classpath:/META-INF/prefab/themes/";
    static final String APPLICATION_STATIC = "classpath:/static/prefab/theme/";
    static final String DEFAULTS_STATIC = "classpath:/META-INF/prefab/thymeleaf/static/";
    static final String DESCRIPTORS = "classpath*:META-INF/prefab/themes/*/theme.properties";

    private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9-]*");
    private static final Pattern DESCRIPTOR_ID = Pattern.compile("/META-INF/prefab/themes/([^/]+)/theme\\.properties$");
    private static final List<String> BASE_STYLESHEETS = List.of("tokens.css", "components.css");

    private final String id;
    private final String name;
    private final List<String> stylesheets;

    private PrefabThemes(String id, String name, List<String> extraStylesheets) {
        this.id = id;
        this.name = name;
        var all = new ArrayList<>(BASE_STYLESHEETS);
        all.addAll(extraStylesheets);
        this.stylesheets = List.copyOf(all);
    }

    /**
     * The built-in theme, without looking at the classpath.
     *
     * @return the default theme
     */
    public static PrefabThemes builtIn() {
        return new PrefabThemes(DEFAULT_ID, "Prefab default", List.of());
    }

    /**
     * Selects a theme from the themes on the classpath.
     *
     * @param resources the classpath to scan
     * @param selected  the id of the theme the application wants
     * @return the selected theme
     * @throws IllegalStateException if two themes have the same id or the selected one does not exist
     */
    public static PrefabThemes select(ResourcePatternResolver resources, String selected) {
        if (!ID.matcher(selected).matches()) {
            throw new IllegalStateException("Invalid prefab.thymeleaf.theme '" + selected
                    + "': a theme id consists of lowercase letters, digits and hyphens");
        }
        var available = discover(resources);
        var descriptor = available.get(selected);
        if (descriptor == null) {
            throw new IllegalStateException("Unknown prefab.thymeleaf.theme '" + selected + "'. Available themes: "
                    + available.keySet().stream().sorted().collect(Collectors.joining(", "))
                    + ". A theme jar must contain META-INF/prefab/themes/" + selected + "/theme.properties");
        }
        return new PrefabThemes(selected, descriptor.getProperty("name", selected),
                extraStylesheets(descriptor));
    }

    /**
     * The id of the selected theme.
     *
     * @return the id
     */
    public String id() {
        return id;
    }

    /**
     * The display name of the selected theme.
     *
     * @return the name from its descriptor, or its id
     */
    public String name() {
        return name;
    }

    /**
     * The stylesheets every page links, as paths without the context path.
     *
     * @return the tokens, the components and the extra stylesheets of the theme, in that order
     */
    public List<String> stylesheets() {
        return stylesheets.stream().map(stylesheet -> URL_PREFIX + stylesheet).toList();
    }

    /**
     * Where the selected theme's templates live; they come after the application's and before Prefab's.
     *
     * @return the resource prefix of the theme's {@code templates/} directory
     */
    public String templateLocation() {
        return LOCATION + id + "/templates/";
    }

    /**
     * Where the static files are looked up for {@value #URL_PREFIX}, in order of precedence: the application, the
     * selected theme, Prefab.
     *
     * @return the resource locations
     */
    public List<String> staticLocations() {
        return List.of(APPLICATION_STATIC, LOCATION + id + "/static/", DEFAULTS_STATIC);
    }

    private static Map<String, Properties> discover(ResourcePatternResolver resources) {
        var found = new HashMap<String, Properties>();
        for (var descriptor : descriptors(resources)) {
            var id = idOf(descriptor);
            if (found.put(id, load(descriptor)) != null) {
                throw new IllegalStateException("Duplicate Prefab theme '" + id
                        + "' on the classpath: remove one of the jars that contain META-INF/prefab/themes/" + id);
            }
        }
        return found;
    }

    private static Resource[] descriptors(ResourcePatternResolver resources) {
        try {
            return resources.getResources(DESCRIPTORS);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not scan the classpath for Prefab themes", e);
        }
    }

    private static String idOf(Resource descriptor) {
        try {
            var matcher = DESCRIPTOR_ID.matcher(descriptor.getURL().toString());
            if (!matcher.find()) {
                throw new IllegalStateException("Cannot determine the theme id of " + descriptor);
            }
            return matcher.group(1);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read the location of " + descriptor, e);
        }
    }

    private static Properties load(Resource descriptor) {
        try {
            return PropertiesLoaderUtils.loadProperties(descriptor);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read the theme descriptor " + descriptor, e);
        }
    }

    private static List<String> extraStylesheets(Properties descriptor) {
        return Arrays.stream(descriptor.getProperty("stylesheets", "").split(","))
                .map(String::trim)
                .filter(stylesheet -> !stylesheet.isEmpty())
                .toList();
    }
}
