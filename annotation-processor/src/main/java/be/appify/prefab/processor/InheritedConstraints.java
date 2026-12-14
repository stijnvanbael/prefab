package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.Decimal;
import be.appify.prefab.core.api.PrefabInternal;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.tools.Diagnostic;

/**
 * Resolves the Jakarta constraints and {@code @Decimal} a {@code @Create} or {@code @Update} parameter inherits from
 * the aggregate component it initialises, so that the rules are declared once, on the field.
 *
 * <p>A parameter inherits only when it maps to a component of the same name and type and declares no constraint of
 * its own: a parameter that declares any constraint keeps exactly what it declares. A {@code @Nullable} parameter
 * makes its own statement about presence and does not inherit {@code @NotNull}, {@code @NotBlank} or
 * {@code @NotEmpty}. {@code -Aprefab.validation.inheritFieldConstraints=false} turns the inheritance off.</p>
 */
@PrefabInternal
public final class InheritedConstraints {
    /** Processor option; {@code false} turns the inheritance off for the whole project. */
    public static final String OPTION = "prefab.validation.inheritFieldConstraints";

    private static final String CONSTRAINTS_PACKAGE = "jakarta.validation.constraints";

    // Writers ask for the same parameter many times; javac prints every note, so each one is reported once per
    // compilation. Weak keys let the set go with its processing environment.
    private static final Map<ProcessingEnvironment, Set<String>> REPORTED =
            Collections.synchronizedMap(new WeakHashMap<>());

    private InheritedConstraints() {
    }

    /**
     * Lists the constraints the parameter inherits from its aggregate component.
     *
     * @param parameter the {@code @Create} constructor parameter or {@code @Update} method parameter
     * @return the inherited annotations; empty when the parameter declares its own or has no matching component
     */
    public static List<? extends AnnotationManifest<?>> of(VariableManifest parameter) {
        if (parameter.element() == null || disabled(parameter) || declaresConstraint(parameter.annotations())) {
            return List.of();
        }
        var inherited = component(parameter)
                .map(field -> VariableManifest.of(field, parameter.processingEnvironment()).annotations())
                .orElse(List.of())
                .stream()
                .filter(InheritedConstraints::isConstraint)
                .filter(annotation -> !parameter.nullable() || !assertsPresence(annotation))
                .toList();
        inherited.forEach(annotation -> note(parameter, annotation));
        return inherited;
    }

    /**
     * Combines the parameter's own annotations with the constraints it inherits.
     *
     * @param parameter the parameter
     * @return the annotations that apply to the generated request component
     */
    public static List<? extends AnnotationManifest<?>> effectiveAnnotations(VariableManifest parameter) {
        var inherited = of(parameter);
        return inherited.isEmpty()
                ? parameter.annotations()
                : Stream.concat(parameter.annotations().stream(), inherited.stream()).toList();
    }

    private static boolean disabled(VariableManifest parameter) {
        return "false".equalsIgnoreCase(parameter.processingEnvironment().getOptions().get(OPTION));
    }

    private static boolean declaresConstraint(List<? extends AnnotationManifest<?>> annotations) {
        return annotations.stream().anyMatch(InheritedConstraints::isConstraint);
    }

    private static boolean isConstraint(AnnotationManifest<?> annotation) {
        return annotation.type().packageName().equals(CONSTRAINTS_PACKAGE) || annotation.type().is(Decimal.class);
    }

    private static boolean assertsPresence(AnnotationManifest<?> annotation) {
        return annotation.type().is(NotNull.class)
                || annotation.type().is(NotBlank.class)
                || annotation.type().is(NotEmpty.class);
    }

    private static Optional<VariableElement> component(VariableManifest parameter) {
        if (!(parameter.element().getEnclosingElement() instanceof ExecutableElement executable)
                || !(executable.getEnclosingElement() instanceof TypeElement type)) {
            return Optional.empty();
        }
        var types = parameter.processingEnvironment().getTypeUtils();
        return type.getEnclosedElements().stream()
                .filter(element -> element.getKind() == ElementKind.FIELD)
                .map(VariableElement.class::cast)
                .filter(field -> field.getSimpleName().contentEquals(parameter.name()))
                .filter(field -> types.isSameType(field.asType(), parameter.element().asType()))
                .findFirst();
    }

    private static void note(VariableManifest parameter, AnnotationManifest<?> annotation) {
        var key = "%s#%s@%s".formatted(parameter.element().getEnclosingElement(), parameter.name(),
                annotation.type().simpleName());
        var reported = REPORTED.computeIfAbsent(parameter.processingEnvironment(),
                environment -> ConcurrentHashMap.newKeySet());
        if (!reported.add(key)) {
            return;
        }
        parameter.processingEnvironment().getMessager().printMessage(Diagnostic.Kind.NOTE,
                "Parameter '%s' inherits @%s from the field of the same name; declare a constraint on the parameter to override it"
                        .formatted(parameter.name(), annotation.type().simpleName()),
                parameter.element());
    }
}
