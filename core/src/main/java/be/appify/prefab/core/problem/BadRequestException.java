package be.appify.prefab.core.problem;


/** Exception to signal invalid input or an invalid requested operation. */
public class BadRequestException extends RuntimeException {
    /**
     * Create a new BadRequestException with a detail message
     * @param detail the detail message
     */
    public BadRequestException(String detail) {
        super(detail);
    }
}
