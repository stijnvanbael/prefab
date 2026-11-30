package be.appify.prefab.thymeleaf;

import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuration of the Thymeleaf frontend, under {@code prefab.thymeleaf}.
 *
 * @param title      the name shown in the header; the link back to the landing page
 * @param homePath   the path of the landing page, without the context path
 * @param theme      the id of the theme: {@code default}, or the id of a theme on the classpath
 * @param stylesheets paths of the application's own stylesheets, linked after the theme's, for example
 *                    {@code /css/brand.css} for a file at {@code static/css/brand.css}
 * @param landing    whether Prefab serves the landing page at {@code homePath}; switch it off to map an own page there
 * @param navigation the order, grouping and visibility of the navigation links
 */
@ConfigurationProperties("prefab.thymeleaf")
public record PrefabThymeleafProperties(
        @DefaultValue("Application") String title,
        @DefaultValue("/ui") String homePath,
        @DefaultValue("default") String theme,
        @DefaultValue List<String> stylesheets,
        @DefaultValue("true") boolean landing,
        @DefaultValue Navigation navigation
) {

    /** Copies the list so that the record stays immutable. */
    public PrefabThymeleafProperties {
        stylesheets = List.copyOf(stylesheets);
    }

    /**
     * How the navigation is arranged.
     *
     * @param groups the headings in the order they are shown; a group that is not listed follows in alphabetical order
     * @param items  what differs from the default per navigation entry, by the key of the entry (for a generated
     *               screen the last segment of its path, such as {@code products})
     */
    public record Navigation(
            @DefaultValue List<String> groups,
            @DefaultValue Map<String, Item> items
    ) {

        /** Copies the collections so that the record stays immutable. */
        public Navigation {
            groups = List.copyOf(groups);
            items = Map.copyOf(items);
        }
    }

    /**
     * What an application changes about one navigation entry; whatever is not set keeps the entry's own value.
     *
     * @param group  the heading to list the entry under; an empty value lists it at the top level
     * @param order  the position within the group, lowest first
     * @param label  the link text
     * @param hidden whether to leave the entry out of the navigation and the landing page
     */
    public record Item(String group, Integer order, String label, boolean hidden) {
    }
}
