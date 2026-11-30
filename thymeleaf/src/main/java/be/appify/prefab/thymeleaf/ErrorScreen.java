package be.appify.prefab.thymeleaf;

import org.springframework.http.HttpStatus;

/**
 * The error page of a screen: not found, bad request, conflict or an unexpected failure. It is rendered by the server
 * with the status of the failure, and never shows an exception message or stack trace of an unexpected error.
 *
 * @param status  the HTTP status of the response
 * @param title   the heading
 * @param message what happened and what the user can do
 */
public record ErrorScreen(int status, String title, String message) implements Titled {

    /**
     * An aggregate or view that does not exist, or that the user may not know about.
     *
     * @param message what was not found
     * @return the screen
     */
    public static ErrorScreen notFound(String message) {
        return of(HttpStatus.NOT_FOUND, "Not found", message);
    }

    /**
     * A request the application cannot process.
     *
     * @param message what is wrong with the request
     * @return the screen
     */
    public static ErrorScreen badRequest(String message) {
        return of(HttpStatus.BAD_REQUEST, "Invalid request", message);
    }

    /**
     * A request that conflicts with the current state.
     *
     * @param message what conflicts
     * @return the screen
     */
    public static ErrorScreen conflict(String message) {
        return of(HttpStatus.CONFLICT, "Conflict", message);
    }

    /**
     * An unexpected failure.
     *
     * @return the screen, with a message that does not reveal the cause
     */
    public static ErrorScreen failure() {
        return of(HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong",
                "The page could not be shown. Please try again later.");
    }

    /**
     * The status of the response.
     *
     * @return the status
     */
    public HttpStatus httpStatus() {
        return HttpStatus.valueOf(status);
    }

    private static ErrorScreen of(HttpStatus status, String title, String message) {
        return new ErrorScreen(status.value(), title, message);
    }
}
