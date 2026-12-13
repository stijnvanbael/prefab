package be.appify.prefab.core.security;

import be.appify.prefab.core.api.PrefabApi;

/**
 * What a tool call does to the data.
 */
@PrefabApi
public enum ToolKind {
    /** Reads records without changing anything. */
    READ("read"),
    /** Creates a record. */
    CREATE("create"),
    /** Changes a record. */
    UPDATE("update"),
    /** Removes a record. */
    DELETE("delete");

    private final String key;

    ToolKind(String key) {
        this.key = key;
    }

    /**
     * The stable name of the kind in logs.
     *
     * @return a lower-case name
     */
    public String key() {
        return key;
    }

    /**
     * Tells whether the call changes data.
     *
     * @return {@code false} for {@link #READ}
     */
    public boolean mutating() {
        return this != READ;
    }
}
