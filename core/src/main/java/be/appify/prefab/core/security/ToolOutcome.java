package be.appify.prefab.core.security;

import be.appify.prefab.core.api.PrefabApi;

/**
 * How a tool call ended.
 */
@PrefabApi
public enum ToolOutcome {
    /** The call succeeded. */
    OK("ok"),
    /** The record does not exist or is out of reach. */
    NOT_FOUND("not-found"),
    /** The principal may not make the call. */
    DENIED("denied"),
    /** The arguments were rejected. */
    INVALID("invalid"),
    /** The client exceeded its budget. */
    RATE_LIMITED("rate-limited"),
    /** The call failed for another reason. */
    ERROR("error");

    private final String key;

    ToolOutcome(String key) {
        this.key = key;
    }

    /**
     * The stable name of the outcome in logs and metrics.
     *
     * @return a lower-case, hyphenated name
     */
    public String key() {
        return key;
    }
}
