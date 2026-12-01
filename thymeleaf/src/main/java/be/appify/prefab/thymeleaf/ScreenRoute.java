package be.appify.prefab.thymeleaf;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Where the screens of one aggregate or view live, so that the breadcrumbs can name every step of a path. A child
 * aggregate's route contains the path variable of its parent, which is how the breadcrumbs follow the parent path.
 *
 * @param template     the collection route with a {@code {}} for each path variable, such as
 *                     {@code /ui/products/{}/product-variants}
 * @param singular     the readable name of one item
 * @param plural       the readable name of the collection
 * @param list         whether the collection has a list screen to link to
 * @param detail       whether an item has a detail screen to link to
 * @param listAccess   the access expression of the list operation
 * @param detailAccess the access expression of the detail operation
 */
public record ScreenRoute(
        String template,
        String singular,
        String plural,
        boolean list,
        boolean detail,
        String listAccess,
        String detailAccess
) {

    /**
     * Compatibility constructor for routes that do not carry operation access expressions.
     */
    public ScreenRoute(String template, String singular, String plural, boolean list, boolean detail) {
        this(template, singular, plural, list, detail, "permitAll()", "permitAll()");
    }

    /**
     * Rejects missing values.
     */
    public ScreenRoute {
        Objects.requireNonNull(template, "template");
        Objects.requireNonNull(singular, "singular");
        Objects.requireNonNull(plural, "plural");
        Objects.requireNonNull(listAccess, "listAccess");
        Objects.requireNonNull(detailAccess, "detailAccess");
    }

    /**
     * The segments of the template.
     *
     * @return the segments, where a path variable is {@code {}}
     */
    List<String> segments() {
        return Arrays.stream(template.split("/")).filter(segment -> !segment.isEmpty()).toList();
    }

    /**
     * Whether a path is the collection of this route.
     *
     * @param path the segments of the path
     * @return {@code true} when the path has this route's shape
     */
    boolean matches(List<String> path) {
        var segments = segments();
        if (segments.size() != path.size()) {
            return false;
        }
        for (var i = 0; i < segments.size(); i++) {
            if (!segments.get(i).equals("{}") && !segments.get(i).equals(path.get(i))) {
                return false;
            }
        }
        return true;
    }
}
