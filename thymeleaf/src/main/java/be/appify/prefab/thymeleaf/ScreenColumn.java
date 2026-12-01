package be.appify.prefab.thymeleaf;

import java.util.Optional;

/**
 * A column of a list screen.
 *
 * @param name      the field name
 * @param label     the column heading
 * @param sortable  whether the list can be sorted by this column
 * @param href      the link that sorts by this column; empty when it is not sortable
 * @param ariaSort  the {@code aria-sort} value: {@code none}, {@code ascending} or {@code descending}
 */
public record ScreenColumn(
        String name,
        String label,
        boolean sortable,
        Optional<String> href,
        String ariaSort,
        String screen
) {

    /** Compatibility constructor for callers without screen localization metadata. */
    public ScreenColumn(String name, String label, boolean sortable, Optional<String> href, String ariaSort) {
        this(name, label, sortable, href, ariaSort, "");
    }

    /**
     * Declares a column; {@link ListScreen} adds the sort link for the current request.
     *
     * @param name     the field name
     * @param sortable whether the list can be sorted by the column
     * @return the column
     */
    public static ScreenColumn of(String name, boolean sortable) {
        return new ScreenColumn(name, Screens.humanize(name), sortable, Optional.empty(), "none", "");
    }

    /** The label key of this column, or empty when no screen type was supplied. */
    public String labelKey() {
        return screen.isEmpty() ? "" : "prefab.%s.%s.label".formatted(screen, name);
    }

    /** Adds the screen type used to resolve this column's label. */
    public ScreenColumn withScreen(String screenName) {
        return new ScreenColumn(name, label, sortable, href, ariaSort, screenName);
    }
}
