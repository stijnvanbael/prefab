package be.appify.prefab.thymeleaf;

import java.util.List;

/** Where the templates of the Thymeleaf frontend live, in the order in which a logical name is resolved. */
public final class ScreenTemplateLocations {
    /** The application's templates; they win over everything else. */
    public static final String APPLICATION = "classpath:/templates/";
    /** The shared pages, fragments and widgets of Prefab; they come last. */
    public static final String DEFAULTS = "classpath:/META-INF/prefab/thymeleaf/templates/";
    /** The locations an application can override, in order of precedence. */
    public static final List<String> OVERRIDABLE = List.of(APPLICATION);

    private ScreenTemplateLocations() {
    }
}
