package be.appify.prefab.spike.frontend;

import be.appify.prefab.core.annotations.Exposure;
import java.util.Set;

/**
 * What every operation carries regardless of its kind.
 *
 * @param access    the access rule
 * @param exposure  the resolved exposure: {@link Exposure#PUBLIC} or {@link Exposure#INTERNAL}, never inherit
 * @param frontends the frontends selected on the operation itself; empty to inherit from the aggregate
 */
public record OperationTraits(Access access, Exposure exposure, Set<String> frontends) {
    /** Copies the selection so that the record stays immutable. */
    public OperationTraits {
        frontends = Set.copyOf(frontends);
    }
}
