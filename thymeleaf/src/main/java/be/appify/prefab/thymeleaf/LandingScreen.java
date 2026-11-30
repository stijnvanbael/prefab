package be.appify.prefab.thymeleaf;

import java.util.List;

/**
 * The landing page: where the application starts and what the current user can open.
 *
 * @param title  the heading
 * @param groups the links to every screen the user may open, grouped as in the navigation
 */
public record LandingScreen(String title, List<NavigationGroup> groups) implements Titled {

    /** Copies the list so that the record stays immutable. */
    public LandingScreen {
        groups = List.copyOf(groups);
    }

    /**
     * Whether there is nothing to open.
     *
     * @return {@code true} when no link is shown
     */
    public boolean empty() {
        return groups.stream().allMatch(group -> group.items().isEmpty());
    }
}
