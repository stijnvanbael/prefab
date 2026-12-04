package be.appify.prefab.core.problem;

/**
 * Exception indicating that a requested resource was not found.
 */
public class NotFoundException extends RuntimeException {
    /**
     * Constructs a new NotFoundException with the specified detail message.
     * @param detail the detail message providing additional context about the resource not found
     */
    public NotFoundException(String detail) {
        super("[%s] was not found".formatted(detail));
    }
}
