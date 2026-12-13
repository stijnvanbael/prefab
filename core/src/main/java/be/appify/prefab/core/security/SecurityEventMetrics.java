package be.appify.prefab.core.security;

/**
 * Counts security events. Implemented with Micrometer when it is on the classpath.
 */
interface SecurityEventMetrics {

    /**
     * Counts one event.
     *
     * @param type
     *         the event type key
     * @param aggregate
     *         the aggregate
     * @param operation
     *         the operation
     * @param outcome
     *         {@code rejected} for a rejected request, the outcome key for a tool call
     */
    void count(String type, String aggregate, String operation, String outcome);

    /**
     * Metrics that count nothing.
     *
     * @return an instance that does nothing
     */
    static SecurityEventMetrics none() {
        return (type, aggregate, operation, outcome) -> {
        };
    }
}
