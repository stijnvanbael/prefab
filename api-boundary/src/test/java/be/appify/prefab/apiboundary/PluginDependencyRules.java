package be.appify.prefab.apiboundary;

import be.appify.prefab.core.api.PrefabInternal;
import com.tngtech.archunit.core.domain.AccessTarget;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMember;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * Finds the places where a built-in plugin module depends on something of the annotation processor that is not plugin
 * API: an internal type, or a member that an API type marks as internal.
 *
 * <p>Every dependency that is tolerated is listed as an exception with its reason, and an exception that no longer
 * matches a dependency is reported, so the list can only shrink or be argued for.</p>
 */
final class PluginDependencyRules {
    private final JavaClasses processor;
    private final JavaClasses pluginModules;
    private final Map<String, String> exceptions;

    PluginDependencyRules(JavaClasses processor, JavaClasses pluginModules, Map<String, String> exceptions) {
        this.processor = processor;
        this.pluginModules = pluginModules;
        this.exceptions = exceptions;
    }

    /** Returns the internal dependencies of the plugin modules that are not covered by an exception. */
    Set<String> violations() {
        var found = new TreeSet<String>();
        dependencies().forEach(dependency -> {
            if (!exceptions.containsKey(dependency.exceptionKey())) {
                found.add(dependency.describe());
            }
        });
        return found;
    }

    /** Returns the exceptions that no plugin module needs any more. */
    Set<String> staleExceptions() {
        var used = new TreeSet<String>();
        dependencies().forEach(dependency -> used.add(dependency.exceptionKey()));
        var stale = new TreeSet<>(exceptions.keySet());
        stale.removeAll(used);
        return stale;
    }

    private Stream<Dependency> dependencies() {
        return pluginModules.stream().flatMap(user -> Stream.concat(typeDependencies(user), memberDependencies(user)));
    }

    private Stream<Dependency> typeDependencies(JavaClass user) {
        return user.getDirectDependenciesFromSelf().stream()
                .map(dependency -> topLevel(dependency.getTargetClass()))
                .filter(this::isInternalProcessorType)
                .map(target -> new Dependency(user, target.getName(), target.getName()));
    }

    private Stream<Dependency> memberDependencies(JavaClass user) {
        return user.getAccessesFromSelf().stream()
                .filter(access -> processor.contain(access.getTargetOwner().getName()))
                .filter(access -> !isInternalProcessorType(topLevel(access.getTargetOwner())))
                .flatMap(access -> internalMember(access).stream())
                .map(member -> new Dependency(user, member.getFullName(),
                        member.getOwner().getName() + "#" + member.getName()));
    }

    private Optional<JavaMember> internalMember(JavaAccess<?> access) {
        AccessTarget target = access.getTarget();
        return target.resolveMember()
                .filter(member -> member.isAnnotatedWith(PrefabInternal.class))
                .map(member -> (JavaMember) member);
    }

    private static JavaClass topLevel(JavaClass type) {
        return type.getEnclosingClass().map(PluginDependencyRules::topLevel).orElse(type);
    }

    private boolean isInternalProcessorType(JavaClass type) {
        return processor.contain(type.getName()) && Tiers.of(type) == Tier.INTERNAL;
    }

    private record Dependency(JavaClass user, String target, String exceptionKey) {
        String describe() {
            return "%s depends on internal %s (exception key: %s)".formatted(user.getName(), target, exceptionKey);
        }
    }
}
