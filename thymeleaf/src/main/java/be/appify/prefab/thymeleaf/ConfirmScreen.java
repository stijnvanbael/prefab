package be.appify.prefab.thymeleaf;

/**
 * A screen that asks the user to confirm an operation before it is carried out, such as a delete. It is a page rather
 * than a script dialog so that it works without JavaScript.
 *
 * @param title   the heading
 * @param message what happens when the user confirms
 * @param action  the path that accepts the confirming {@code POST}
 * @param submit  the label of the confirming button
 * @param cancel  where the user goes back to
 */
public record ConfirmScreen(String title, String message, String action, String submit, ScreenLink cancel)
        implements Titled {
}
