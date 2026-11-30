package be.appify.prefab.thymeleaf;

/**
 * An operation the detail screen offers for the item it shows.
 *
 * @param label the text of the link or button
 * @param href  where the action goes: a form or confirmation screen, or the endpoint that runs it
 * @param post  whether the action runs the operation right away with a {@code POST}; otherwise it links to a screen
 *              that asks for input or confirmation
 */
public record ScreenAction(String label, String href, boolean post) {

    /**
     * An action that opens a form or confirmation screen.
     *
     * @param label the text of the link
     * @param href  the path of the screen
     * @return the action
     */
    public static ScreenAction link(String label, String href) {
        return new ScreenAction(label, href, false);
    }

    /**
     * An action that runs the operation without further input.
     *
     * @param label the text of the button
     * @param href  the path that accepts the {@code POST}
     * @return the action
     */
    public static ScreenAction button(String label, String href) {
        return new ScreenAction(label, href, true);
    }
}
