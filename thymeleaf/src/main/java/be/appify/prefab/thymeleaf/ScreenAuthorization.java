package be.appify.prefab.thymeleaf;

/**
 * Evaluates the access expression of a generated screen operation for the current user.
 */
@FunctionalInterface
public interface ScreenAuthorization {
    /**
     * Whether the current user satisfies an operation's access expression.
     *
     * @param expression the Spring Security method-security expression
     * @return whether the expression grants access
     */
    boolean allows(String expression);

    /**
     * Allows screen links when Spring Method Security is not configured.
     */
    static ScreenAuthorization allowAll() {
        return ignored -> true;
    }
}
