package be.appify.prefab.thymeleaf;

import java.util.Objects;

/**
 * One link of the main navigation. The generated screen controllers contribute one per exposed aggregate and view; an
 * application contributes its own through a {@link NavigationContributor} bean.
 *
 * @param key   identifies the entry in {@code prefab.thymeleaf.navigation.items.<key>}, where an application changes
 *              its group, order or label or hides it. Entries with the same key are shown once
 * @param label the link text
 * @param href  the target path, without the context path of the application
 * @param group the heading the entry is listed under; empty for the top level
 * @param order the position within its group, lowest first; entries with the same order are sorted by label
 */
public record NavigationEntry(String key, String label, String href, String group, int order) {
    /** The order of an entry that does not choose one. */
    public static final int DEFAULT_ORDER = 100;

    /** Rejects missing values, so that a broken contribution is found where it is made. */
    public NavigationEntry {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(label, "label");
        Objects.requireNonNull(href, "href");
        group = group == null ? "" : group;
    }

    /**
     * Creates an entry at the top level with the default order.
     *
     * @param key   the key of the entry
     * @param label the link text
     * @param href  the target path
     * @return the entry
     */
    public static NavigationEntry of(String key, String label, String href) {
        return new NavigationEntry(key, label, href, "", DEFAULT_ORDER);
    }

    /**
     * Lists the entry under a heading.
     *
     * @param heading the name of the group
     * @return the entry in that group
     */
    public NavigationEntry inGroup(String heading) {
        return new NavigationEntry(key, label, href, heading, order);
    }

    /**
     * Positions the entry within its group.
     *
     * @param position the order, lowest first
     * @return the entry at that position
     */
    public NavigationEntry withOrder(int position) {
        return new NavigationEntry(key, label, href, group, position);
    }
}
