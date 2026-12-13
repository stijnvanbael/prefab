package be.appify.prefab.core.security;

import be.appify.prefab.core.api.PrefabApi;

/**
 * The kinds of security event that Prefab records for a request.
 *
 * <p>The {@linkplain #key() key} is the value of the {@code type} tag of the {@code prefab.security.events} counter
 * and of the {@code type} field of the log event. There is one more event, the {@link ToolCall}, which has its own
 * type key.</p>
 */
@PrefabApi
public enum SecurityEventType {
    /** The request carried no valid credentials (HTTP 401). */
    AUTHENTICATION_FAILURE("authentication-failure", true),
    /** The principal is known but may not do this (HTTP 403). */
    ACCESS_DENIED("access-denied", true),
    /**
     * The record does not exist or is out of reach (HTTP 404). A record of another owner or tenant answers exactly
     * like an absent one, so owner and tenant misses are recorded as this type.
     */
    NOT_FOUND("not-found", false),
    /** The client exceeded its request budget (HTTP 429). */
    RATE_LIMITED("rate-limited", true),
    /** The request was rejected as malformed or invalid (HTTP 400). */
    VALIDATION_FAILED("validation-failed", false);

    private final String key;
    private final boolean warning;

    SecurityEventType(String key, boolean warning) {
        this.key = key;
        this.warning = warning;
    }

    /**
     * The stable name of the type in logs and metrics.
     *
     * @return a lower-case, hyphenated name
     */
    public String key() {
        return key;
    }

    /**
     * Tells whether the event is logged as a warning, instead of at info level.
     *
     * @return {@code true} for rejections that are suspicious in themselves
     */
    boolean warning() {
        return warning;
    }
}
