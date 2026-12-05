package be.appify.prefab.apiboundary;

import be.appify.prefab.core.api.CallOnly;
import be.appify.prefab.core.api.Implementable;
import be.appify.prefab.core.api.PrefabInternal;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaMember;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.domain.JavaType;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;
import java.util.List;
import java.util.stream.Stream;

/** The rules that keep the tiers of decision-020 explicit and the application-facing signatures clean. */
final class BoundaryRules {
    private BoundaryRules() {
    }

    /** Returns the public types that neither carry a tier marker nor sit in a marked package. */
    static List<String> untieredTypes(JavaClasses classes) {
        return classes.stream()
                .filter(RuntimeArtifacts::isPublicType)
                .filter(type -> Tiers.declared(type).isEmpty())
                .map(JavaClass::getName)
                .sorted()
                .toList();
    }

    /**
     * Returns the API interfaces and abstract classes that are not classified as either {@code @Implementable} or
     * {@code @CallOnly}, and those that carry both markers. The classification decides what a minor release may add to
     * the type, so it has to be explicit (TASK-460).
     */
    static List<String> unclassifiedExtensionTypes(JavaClasses classes) {
        return classes.stream()
                .filter(RuntimeArtifacts::isPublicType)
                .filter(BoundaryRules::isExtensionType)
                .filter(type -> Tiers.of(type) == Tier.API)
                .filter(type -> type.isAnnotatedWith(Implementable.class) == type.isAnnotatedWith(CallOnly.class))
                .map(JavaClass::getName)
                .sorted()
                .toList();
    }

    /** Returns the types that carry a classification marker without being an API interface or abstract class. */
    static List<String> misplacedClassifications(JavaClasses classes) {
        return classes.stream()
                .filter(type -> type.isAnnotatedWith(Implementable.class) || type.isAnnotatedWith(CallOnly.class))
                .filter(type -> !isExtensionType(type) || Tiers.of(type) != Tier.API)
                .map(JavaClass::getName)
                .sorted()
                .toList();
    }

    /**
     * Returns the concrete API classes that application code could subclass: not final and constructible from outside.
     * A subclass would turn every later change to the class into a possible break, so a concrete API class is final
     * unless it is an exception, which applications may extend (TASK-465).
     */
    static List<String> openConcreteClasses(JavaClasses classes) {
        return classes.stream()
                .filter(RuntimeArtifacts::isPublicType)
                .filter(type -> Tiers.of(type) == Tier.API)
                .filter(type -> !type.isInterface() && !type.isAnnotation() && !type.isEnum() && !type.isRecord())
                .filter(type -> !type.getModifiers().contains(JavaModifier.ABSTRACT)
                        && !type.getModifiers().contains(JavaModifier.FINAL))
                .filter(type -> !type.isAssignableTo(Throwable.class))
                .filter(type -> type.getConstructors().stream().anyMatch(BoundaryRules::isVisible))
                .map(JavaClass::getName)
                .sorted()
                .toList();
    }

    /**
     * Returns the application-facing annotation types that lack an explicit {@code @Target} or {@code @Retention}.
     * Without {@code @Target} an annotation compiles on any declaration, where Prefab ignores it, and adding one later
     * breaks code that compiles today. Use {@code @Target({})} for an annotation that only configures another one
     * (TASK-474).
     */
    static List<String> annotationsWithoutTargetOrRetention(JavaClasses classes) {
        return classes.stream()
                .filter(RuntimeArtifacts::isPublicType)
                .filter(JavaClass::isAnnotation)
                .filter(type -> Tiers.of(type) != Tier.INTERNAL)
                .filter(type -> !type.isAnnotatedWith(Target.class) || !type.isAnnotatedWith(Retention.class))
                .map(JavaClass::getName)
                .sorted()
                .toList();
    }

    private static boolean isExtensionType(JavaClass type) {
        return !type.isAnnotation() && !type.isEnum() && !type.isRecord()
                && (type.isInterface() || type.getModifiers().contains(JavaModifier.ABSTRACT));
    }

    /**
     * Returns the public and protected signatures of application-facing and generated-code support types that expose
     * a type of a tier their callers may not use.
     */
    static List<String> signatureViolations(JavaClasses classes) {
        return classes.stream()
                .filter(RuntimeArtifacts::isPublicType)
                .filter(type -> Tiers.of(type) != Tier.INTERNAL)
                .flatMap(type -> exposures(type, classes))
                .filter(exposure -> !exposure.owner().mayExpose().contains(Tiers.of(exposure.exposed())))
                .map(Exposure::describe)
                .sorted()
                .toList();
    }

    private static Stream<Exposure> exposures(JavaClass type, JavaClasses classes) {
        var owner = Tiers.of(type);
        return Stream.concat(supertypes(type), members(type))
                .filter(exposed -> classes.contain(exposed.type().getName()))
                .map(exposed -> new Exposure(owner, exposed.where(), exposed.type()));
    }

    private static Stream<Exposed> supertypes(JavaClass type) {
        var where = type.getName() + " extends/implements";
        var supertypes = Stream.concat(type.getSuperclass().stream(), type.getInterfaces().stream())
                .flatMap(supertype -> involved(supertype, where));
        var bounds = type.getTypeParameters().stream()
                .flatMap(parameter -> parameter.getUpperBounds().stream())
                .flatMap(bound -> involved(bound, type.getName() + " type parameter"));
        return Stream.concat(supertypes, bounds);
    }

    private static Stream<Exposed> members(JavaClass type) {
        var fields = type.getFields().stream()
                .filter(BoundaryRules::isVisible)
                .flatMap(field -> involved(field.getType(), field.getFullName()));
        var codeUnits = Stream.concat(type.getMethods().stream(), type.getConstructors().stream())
                .filter(BoundaryRules::isVisible)
                .flatMap(BoundaryRules::signature);
        return Stream.concat(fields, codeUnits);
    }

    private static Stream<Exposed> signature(JavaCodeUnit unit) {
        var where = unit.getFullName();
        var parameters = unit.getParameters().stream().flatMap(parameter -> involved(parameter.getType(), where));
        var thrown = unit.getThrowsClause().getTypes().stream().flatMap(type -> involved(type, where));
        var bounds = unit.getTypeParameters().stream()
                .flatMap(parameter -> parameter.getUpperBounds().stream())
                .flatMap(bound -> involved(bound, where));
        var returned = involved(unit.getReturnType(), where);
        return Stream.of(parameters, thrown, bounds, returned).flatMap(stream -> stream);
    }

    private static Stream<Exposed> involved(JavaType type, String where) {
        return type.getAllInvolvedRawTypes().stream().map(raw -> new Exposed(where, raw));
    }

    /** A public or protected member is part of the tier of its type unless it is explicitly marked internal. */
    private static boolean isVisible(JavaMember member) {
        var modifiers = member.getModifiers();
        return (modifiers.contains(JavaModifier.PUBLIC) || modifiers.contains(JavaModifier.PROTECTED))
                && !modifiers.contains(JavaModifier.SYNTHETIC) && !modifiers.contains(JavaModifier.BRIDGE)
                && !member.isAnnotatedWith(PrefabInternal.class);
    }

    private record Exposed(String where, JavaClass type) {
    }

    private record Exposure(Tier owner, String where, JavaClass exposed) {
        String describe() {
            return "%s exposes %s (%s) in a %s signature".formatted(where, exposed.getName(), Tiers.of(exposed), owner);
        }
    }
}
