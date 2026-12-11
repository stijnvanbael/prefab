package be.appify.prefab.core.owner;

/**
 * Thrown when a record with an {@link be.appify.prefab.core.annotations.Owner @Owner} field is created and the
 * current principal cannot be resolved, so there is nobody to own the record.
 */
public class OwnerRequiredException extends RuntimeException {

    /** Creates the exception. */
    public OwnerRequiredException() {
        super("An authenticated principal is required to own this record");
    }
}
