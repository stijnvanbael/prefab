package be.appify.prefab.thymeleaf;

import java.util.List;

/**
 * The links of the navigation under one heading.
 *
 * @param name  the heading; empty for the links at the top level
 * @param items the links, in the configured order
 */
public record NavigationGroup(String name, List<NavigationItem> items) {

    /** Copies the list so that the record stays immutable. */
    public NavigationGroup {
        items = List.copyOf(items);
    }

    /**
     * Whether the group has a heading.
     *
     * @return {@code false} for the links at the top level
     */
    public boolean named() {
        return !name.isEmpty();
    }
}
