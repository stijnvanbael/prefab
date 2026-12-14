package be.appify.prefab.streams.mongodb;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuration of the MongoDB stream state repository.
 *
 * @param initializeSchema whether the prefab_stream_* collections and indexes are created on startup:
 *         always creates the missing ones on every start, never leaves them to the application
 */
@ConfigurationProperties("prefab.streams.state")
public record MongoStreamsProperties(@DefaultValue("always") InitializeSchema initializeSchema) {
    /** Creates properties, defaulting to {@link InitializeSchema#ALWAYS}. */
    public MongoStreamsProperties {
        initializeSchema = initializeSchema == null ? InitializeSchema.ALWAYS : initializeSchema;
    }

    /** Schema initialization mode, like Spring Batch's. */
    public enum InitializeSchema {
        /** Create the missing collections and indexes on every start. */
        ALWAYS,
        /** Never touch the schema; the application manages the collections and indexes. */
        NEVER
    }
}
