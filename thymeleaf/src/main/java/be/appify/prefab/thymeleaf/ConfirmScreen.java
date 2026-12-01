package be.appify.prefab.thymeleaf;

import java.util.Optional;

/**
 * A screen that asks the user to confirm an operation before it is carried out, such as a delete. It is a page rather
 * than a script dialog so that it works without JavaScript.
 *
 * @param title   the heading
 * @param message what happens when the user confirms
 * @param action  the path that accepts the confirming {@code POST}
 * @param submit  the label of the confirming button
 * @param cancel  where the user goes back to, when that screen is accessible
 */
public record ConfirmScreen(String title, String message, String action, String submit, Optional<ScreenLink> cancel)
        implements Titled {
    /**
     * Compatibility constructor for callers that always supply a cancel link.
     */
    public ConfirmScreen(String title, String message, String action, String submit, ScreenLink cancel) {
        this(title, message, action, submit, Optional.ofNullable(cancel));
    }
}
