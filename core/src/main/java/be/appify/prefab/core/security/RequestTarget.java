package be.appify.prefab.core.security;

import be.appify.prefab.core.api.PrefabApi;

/**
 * What a request was aimed at: the aggregate and the operation of the generated (or hand-written) endpoint.
 *
 * <p>Both values come from the application's code, never from the request, so they are safe to use as metric tags.</p>
 *
 * @param aggregate
 *         the aggregate, for example {@code Order}
 * @param operation
 *         the operation, for example {@code getById}
 */
@PrefabApi
public record RequestTarget(String aggregate, String operation) {
    private static final String UNKNOWN_VALUE = "unknown";
    private static final RequestTarget UNKNOWN = new RequestTarget(UNKNOWN_VALUE, UNKNOWN_VALUE);

    /** Makes sure both values are present. */
    public RequestTarget {
        if (aggregate == null || aggregate.isBlank() || operation == null || operation.isBlank()) {
            throw new IllegalArgumentException("aggregate and operation must not be blank");
        }
    }

    /**
     * The target of a request that no endpoint of the application handles, such as a request that failed
     * authentication on a path that does not exist.
     *
     * @return the target whose aggregate and operation are {@code unknown}
     */
    public static RequestTarget unknown() {
        return UNKNOWN;
    }
}
