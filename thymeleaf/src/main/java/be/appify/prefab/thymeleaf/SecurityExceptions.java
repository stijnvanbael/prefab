package be.appify.prefab.thymeleaf;

/**
 * Recognizes Spring Security's access exceptions without a compile-time dependency on Spring Security, which is
 * optional for an application.
 */
final class SecurityExceptions {
    private static final String SECURITY_PACKAGE = "org.springframework.security.";

    private SecurityExceptions() {
    }

    /**
     * Whether the exception is a security decision that the security filter chain must handle: access denied or an
     * authentication failure.
     *
     * @param exception the exception
     * @return {@code true} for exceptions of Spring Security that deny access
     */
    static boolean isAccessDenied(Throwable exception) {
        for (Class<?> type = exception.getClass(); type != null; type = type.getSuperclass()) {
            var name = type.getName();
            if (name.startsWith(SECURITY_PACKAGE)
                    && (name.endsWith("AccessDeniedException") || name.endsWith("AuthenticationException"))) {
                return true;
            }
        }
        return false;
    }
}
