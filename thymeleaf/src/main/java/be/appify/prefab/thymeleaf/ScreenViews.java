package be.appify.prefab.thymeleaf;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.core.io.ResourceLoader;

/**
 * Resolves the logical template name of a screen (decision-017). Each screen has a stable name derived from the fully
 * qualified aggregate or view type and the kind of screen, {@code prefab/screens/<type>/<kind>}. An application or
 * theme that provides that template replaces the screen of one type; otherwise the shared page
 * {@code prefab/screens/<kind>} renders it from the screen model. The template resolvers then decide which resource
 * provides the name, in the documented order: application, theme, Prefab defaults.
 */
public class ScreenViews {
    private static final String PREFIX = "prefab/screens/";

    private final ResourceLoader resources;
    private final List<String> locations;
    private final Map<String, Boolean> overrides = new ConcurrentHashMap<>();

    /**
     * Creates the resolver.
     *
     * @param resources finds the templates of the application
     */
    public ScreenViews(ResourceLoader resources) {
        this(resources, ScreenTemplateLocations.OVERRIDABLE);
    }

    /**
     * Creates the resolver for an application that selected a theme.
     *
     * @param resources the loader of the resources
     * @param locations where a type-specific page can come from, in order of precedence: application, then theme
     */
    public ScreenViews(ResourceLoader resources, List<String> locations) {
        this.resources = resources;
        this.locations = List.copyOf(locations);
    }

    /**
     * The template of a list screen.
     *
     * @param type the fully qualified name of the aggregate or view
     * @return the logical template name
     */
    public String list(String type) {
        return screen(type, "list");
    }

    /**
     * The template of a detail screen.
     *
     * @param type the fully qualified name of the aggregate or view
     * @return the logical template name
     */
    public String detail(String type) {
        return screen(type, "detail");
    }

    /**
     * The template of a form screen.
     *
     * @param type the fully qualified name of the aggregate or view
     * @return the logical template name
     */
    public String form(String type) {
        return screen(type, "form");
    }

    /**
     * The template of a screen that asks for confirmation.
     *
     * @param type the fully qualified name of the aggregate or view
     * @return the logical template name
     */
    public String confirm(String type) {
        return screen(type, "confirm");
    }

    /**
     * The template of the landing page.
     *
     * @return the logical template name
     */
    public String landing() {
        return PREFIX + "landing";
    }

    /**
     * The template of the error screen.
     *
     * @return the logical template name
     */
    public String error() {
        return PREFIX + "error";
    }

    private String screen(String type, String kind) {
        var specific = PREFIX + type + "/" + kind;
        return overrides.computeIfAbsent(specific, this::exists) ? specific : PREFIX + kind;
    }

    // A type-specific page can only come from the application or a theme; the defaults ship none
    private boolean exists(String name) {
        return locations.stream()
                .anyMatch(location -> resources.getResource(location + name + ".html").exists());
    }
}
