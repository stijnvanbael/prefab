package be.appify.prefab.maven.eject;

import java.nio.file.Path;

/**
 * One thing an ejection did, or in a dry run would do.
 *
 * @param kind what happened
 * @param path the file concerned, relative to the project directory
 */
public record Change(Kind kind, Path path) {

    /** What happened to a file. */
    public enum Kind {
        /** The file was copied into the source tree of the project. */
        COPIED,
        /** The source tree already holds a file with exactly this content. */
        UNCHANGED,
        /** The source tree holds a different file with this name, which is never overwritten. */
        KEPT,
        /** Prefab annotations were removed from the file. */
        STRIPPED,
        /** The file was edited, as the pom is to drop the annotation processor. */
        EDITED
    }
}
