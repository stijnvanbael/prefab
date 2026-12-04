package be.appify.prefab.apiboundary;

import be.appify.prefab.core.api.PrefabInternal;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMember;
import com.tngtech.archunit.core.domain.JavaModifier;
import java.util.List;
import java.util.stream.Stream;

/**
 * The rules that keep the binary compatibility check of a module in line with its tiers (decision-020): it compares
 * exactly the API tier, resolved the way {@link Tiers} resolves it.
 */
final class CompatibilityRules {
    private CompatibilityRules() {
    }

    /** Returns the public types that the filter compares although they are not API. */
    static List<String> comparedNonApiTypes(JavaClasses classes, CompatibilityFilter filter) {
        return publicTypes(classes)
                .filter(type -> Tiers.of(type) != Tier.API)
                .filter(filter::compares)
                .map(type -> type.getName() + " (" + Tiers.of(type) + ")")
                .sorted()
                .toList();
    }

    /**
     * Returns the API types that the filter does not compare. A type that an exclude names exactly is an acknowledged
     * break and not reported.
     */
    static List<String> uncomparedApiTypes(JavaClasses classes, CompatibilityFilter filter) {
        return publicTypes(classes)
                .filter(type -> Tiers.of(type) == Tier.API)
                .filter(type -> !filter.compares(type))
                .filter(type -> !filter.excludesByName(type))
                .map(JavaClass::getName)
                .sorted()
                .toList();
    }

    /** Returns the public or protected members marked internal of compared types that the filter does not exclude. */
    static List<String> comparedInternalMembers(JavaClasses classes, CompatibilityFilter filter) {
        return publicTypes(classes)
                .filter(filter::compares)
                .flatMap(type -> type.getMembers().stream())
                .filter(member -> member.isAnnotatedWith(PrefabInternal.class))
                .filter(CompatibilityRules::isVisible)
                .filter(member -> !filter.excludesMember(member))
                .map(JavaMember::getFullName)
                .sorted()
                .toList();
    }

    private static Stream<JavaClass> publicTypes(JavaClasses classes) {
        return classes.stream().filter(RuntimeArtifacts::isPublicType);
    }

    private static boolean isVisible(JavaMember member) {
        var modifiers = member.getModifiers();
        return modifiers.contains(JavaModifier.PUBLIC) || modifiers.contains(JavaModifier.PROTECTED);
    }
}
