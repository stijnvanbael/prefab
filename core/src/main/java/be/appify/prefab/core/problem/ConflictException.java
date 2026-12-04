package be.appify.prefab.core.problem;


/** Exception to signal a conflict with the current application state. */
public class ConflictException extends RuntimeException {
    /**
     * Create a new ConflictException with a detail message
     *
     * @param detail
     *         the detail message
     */
    public ConflictException(String detail) {
        super(detail);
    }
}
