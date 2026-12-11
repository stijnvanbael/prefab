package be.appify.prefab.core.owner;

import be.appify.prefab.core.api.CallOnly;
import be.appify.prefab.core.api.PrefabApi;
import java.util.Optional;

/**
 * The records the current principal may reach: all of them, those of one owner, or none.
 *
 * <p>Generated services resolve the scope once per operation. {@link #none()} is the safe default: it applies when
 * the principal is anonymous or cannot be resolved.</p>
 */
@PrefabApi
@CallOnly
public sealed interface OwnerScope {

    /**
     * Scope that reaches the records of every owner.
     *
     * @return the unrestricted scope
     */
    static OwnerScope all() {
        return All.INSTANCE;
    }

    /**
     * Scope that reaches the records of one owner.
     *
     * @param ownerId the identifier of the owner
     * @return the scope restricted to that owner
     */
    static OwnerScope only(String ownerId) {
        return new Only(ownerId);
    }

    /**
     * Scope that reaches no record.
     *
     * @return the empty scope
     */
    static OwnerScope none() {
        return None.INSTANCE;
    }

    /**
     * Tells whether a record of the given owner is reachable.
     *
     * @param ownerId the identifier of the record's owner, possibly {@code null} for a record without owner
     * @return {@code true} when the record is reachable
     */
    boolean permits(String ownerId);

    /**
     * Tells whether no record at all is reachable, so a query can be skipped.
     *
     * @return {@code true} for the empty scope
     */
    default boolean isDenied() {
        return false;
    }

    /**
     * The owner a query must be restricted to.
     *
     * @return the owner identifier, or empty when the scope is not restricted to one owner
     */
    default Optional<String> restrictedTo() {
        return Optional.empty();
    }

    /** Reaches every record. */
    record All() implements OwnerScope {
        private static final All INSTANCE = new All();

        @Override
        public boolean permits(String ownerId) {
            return true;
        }
    }

    /**
     * Reaches the records of one owner.
     *
     * @param ownerId the identifier of the owner
     */
    record Only(String ownerId) implements OwnerScope {

        /** Creates the scope. */
        public Only {
            if (ownerId == null || ownerId.isBlank()) {
                throw new IllegalArgumentException("ownerId must not be blank");
            }
        }

        @Override
        public boolean permits(String ownerId) {
            return this.ownerId.equals(ownerId);
        }

        @Override
        public Optional<String> restrictedTo() {
            return Optional.of(ownerId);
        }
    }

    /** Reaches no record. */
    record None() implements OwnerScope {
        private static final None INSTANCE = new None();

        @Override
        public boolean permits(String ownerId) {
            return false;
        }

        @Override
        public boolean isDenied() {
            return true;
        }
    }
}
