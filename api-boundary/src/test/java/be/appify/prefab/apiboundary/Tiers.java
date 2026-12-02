package be.appify.prefab.apiboundary;

import be.appify.prefab.core.api.GeneratedCodeSupport;
import be.appify.prefab.core.api.Incubating;
import be.appify.prefab.core.api.PrefabApi;
import be.appify.prefab.core.api.PrefabInternal;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.properties.HasAnnotations;
import java.util.Optional;
import java.util.stream.Stream;

/** Resolves the tier of a type: its own marker, then its enclosing types', then its package's. */
final class Tiers {
    private static final String INTERNAL_PACKAGE = ".internal";

    private Tiers() {
    }

    /** Returns the tier a marker or an {@code internal} package assigns to the type, if any. */
    static Optional<Tier> declared(JavaClass type) {
        for (var current = Optional.of(type); current.isPresent(); current = current.get().getEnclosingClass()) {
            var tier = markedTier(current.get());
            if (tier.isPresent()) {
                return tier;
            }
        }
        return markedTier(type.getPackage()).or(() -> internalPackage(type));
    }

    /** Returns the tier of the type; a type without a marker is internal. */
    static Tier of(JavaClass type) {
        return declared(type).orElse(Tier.INTERNAL);
    }

    private static Optional<Tier> internalPackage(JavaClass type) {
        var packageName = type.getPackageName();
        return packageName.endsWith(INTERNAL_PACKAGE) || packageName.contains(INTERNAL_PACKAGE + ".")
                ? Optional.of(Tier.INTERNAL)
                : Optional.empty();
    }

    private static Optional<Tier> markedTier(HasAnnotations<?> element) {
        return Stream.of(
                        Optional.of(Tier.API).filter(ignored -> element.isAnnotatedWith(PrefabApi.class)),
                        Optional.of(Tier.INCUBATING).filter(ignored -> element.isAnnotatedWith(Incubating.class)),
                        Optional.of(Tier.GENERATED_CODE_SUPPORT)
                                .filter(ignored -> element.isAnnotatedWith(GeneratedCodeSupport.class)),
                        Optional.of(Tier.INTERNAL).filter(ignored -> element.isAnnotatedWith(PrefabInternal.class)))
                .flatMap(Optional::stream)
                .findFirst();
    }
}
