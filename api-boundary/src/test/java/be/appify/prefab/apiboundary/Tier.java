package be.appify.prefab.apiboundary;

import java.util.Set;

/** The compatibility tiers of decision-020. */
enum Tier {
    API,
    INCUBATING,
    GENERATED_CODE_SUPPORT,
    INTERNAL;

    /**
     * Returns the tiers whose types a public signature of this tier may expose.
     *
     * <p>Application code sees API and incubating signatures, so these must not leak a type the application may not
     * use. Generated code may use API and generated-code support types. Internal signatures are unrestricted.</p>
     */
    Set<Tier> mayExpose() {
        return switch (this) {
            case API -> Set.of(API);
            case INCUBATING -> Set.of(API, INCUBATING);
            case GENERATED_CODE_SUPPORT -> Set.of(API, GENERATED_CODE_SUPPORT);
            case INTERNAL -> Set.of(API, INCUBATING, GENERATED_CODE_SUPPORT, INTERNAL);
        };
    }

    /** Whether application code may depend on a type of this tier. */
    boolean applicationFacing() {
        return this == API || this == INCUBATING;
    }
}
