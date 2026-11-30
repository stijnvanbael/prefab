package org.springframework.security.access;

/**
 * Stands in for Spring Security's exception of the same name, which the module recognizes by name because Spring
 * Security is optional and not on the test classpath.
 */
public class AccessDeniedException extends RuntimeException {

    /**
     * Creates the exception.
     *
     * @param message the message
     */
    public AccessDeniedException(String message) {
        super(message);
    }
}
