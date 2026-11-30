package be.appify.prefab.thymeleaf;

import jakarta.servlet.http.HttpServletRequest;
import java.security.Principal;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.springframework.core.io.DefaultResourceLoader;

/**
 * What the shared layout shows around a page: the application title, the navigation, the breadcrumbs and the current
 * user. The layout reads it as the expression object {@code #prefab} (see {@link PrefabShellDialect}), so every page
 * that uses the layout gets the shell, whether a generated screen controller or an application's own controller
 * renders it.
 */
public class PrefabShell {
    private final PrefabThymeleafProperties properties;
    private final Navigation navigation;
    private final Breadcrumbs breadcrumbs;
    private final PrefabThemes theme;
    private final TemplateOverrides overrides;

    /**
     * Creates the shell with the built-in theme.
     *
     * @param properties  the configured title and home path
     * @param navigation  the links of the main navigation
     * @param breadcrumbs builds the trail of a page
     */
    public PrefabShell(PrefabThymeleafProperties properties, Navigation navigation, Breadcrumbs breadcrumbs) {
        this(properties, navigation, breadcrumbs, PrefabThemes.builtIn(),
                new TemplateOverrides(new DefaultResourceLoader()));
    }

    /**
     * Creates the shell.
     *
     * @param properties  the configured title and home path
     * @param navigation  the links of the main navigation
     * @param breadcrumbs builds the trail of a page
     * @param theme       the selected theme, which supplies the stylesheets
     */
    public PrefabShell(
            PrefabThymeleafProperties properties,
            Navigation navigation,
            Breadcrumbs breadcrumbs,
            PrefabThemes theme
    ) {
        this(properties, navigation, breadcrumbs, theme, new TemplateOverrides(new DefaultResourceLoader()));
    }

    /**
     * Creates the shell and the explicit resolver for named fragments and widgets.
     *
     * @param properties the configured title and home path
     * @param navigation the navigation links
     * @param breadcrumbs the breadcrumb builder
     * @param theme the selected theme
     * @param overrides the application/theme template override resolver
     */
    public PrefabShell(
            PrefabThymeleafProperties properties,
            Navigation navigation,
            Breadcrumbs breadcrumbs,
            PrefabThemes theme,
            TemplateOverrides overrides
    ) {
        this.properties = properties;
        this.navigation = navigation;
        this.breadcrumbs = breadcrumbs;
        this.theme = theme;
        this.overrides = overrides;
    }

    /**
     * The shell of the page that a request asks for.
     *
     * @param request the request of the page
     * @return the shell around that page
     */
    public Page page(HttpServletRequest request) {
        return new Page(request);
    }

    static String pathOf(HttpServletRequest request) {
        var uri = request.getRequestURI();
        var context = request.getContextPath();
        var path = context != null && !context.isEmpty() && uri.startsWith(context) ? uri.substring(context.length()) : uri;
        return path.length() > 1 && path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
    }

    /** The shell around one page; the layout reaches it as {@code #prefab}. */
    public final class Page {
        private final HttpServletRequest request;

        private Page(HttpServletRequest request) {
            this.request = request;
        }

        /**
         * The name of the application, shown in the header.
         *
         * @return the configured title
         */
        public String title() {
            return properties.title();
        }

        /**
         * The path of the landing page.
         *
         * @return the path, without context path
         */
        public String homePath() {
            return properties.homePath();
        }

        /**
         * The stylesheets of the page: those of the selected theme, then the application's own.
         *
         * @return the paths, without context path, in the order they are linked
         */
        public List<String> stylesheets() {
            return Stream.concat(theme.stylesheets().stream(), properties.stylesheets().stream()).toList();
        }

        /**
         * The navigation links the current user may open.
         *
         * @return the groups of links
         */
        public List<NavigationGroup> navigation() {
            return navigation.groups(pathOf(request));
        }

        /**
         * The steps from the landing page to this page.
         *
         * @param screen the screen model of the page, or {@code null} for a page without one
         * @return the steps
         */
        public List<Breadcrumb> breadcrumbs(Object screen) {
            return breadcrumbs.trail(pathOf(request), screen);
        }

        /**
         * The name of the signed-in user.
         *
         * @return the name; empty for an anonymous visitor
         */
        public Optional<String> user() {
            return Optional.ofNullable(request.getUserPrincipal()).map(Principal::getName);
        }

        /** Resolves a screen-specific named fragment before its shared fallback. */
        public String fragment(String screen, String kind, String name, String fallback) {
            return overrides.fragment(screen, kind, name, fallback);
        }

        /** Resolves a field-specific then Java-type-specific widget across application, theme and defaults. */
        public String widget(String screen, String field, String javaType, String fallback) {
            return overrides.widget(screen, field, javaType, fallback);
        }

        /** Resolves a form field-specific then Java-type-specific input template. */
        public String input(String screen, String field, String javaType, String fallback) {
            return overrides.input(screen, field, javaType, fallback);
        }
    }
}
