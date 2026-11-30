package be.appify.prefab.thymeleaf;

/**
 * What a successful form operation leads to: the screen to redirect to, and the message that screen shows.
 *
 * @param path    the path to redirect to
 * @param message the message to show there once
 */
public record FormOutcome(String path, String message) {

    /**
     * Redirects to a screen.
     *
     * @param path    the path
     * @param message the message
     * @return the outcome
     */
    public static FormOutcome redirect(String path, String message) {
        return new FormOutcome(path, message);
    }
}
