package be.appify.prefab.processor.rest;

import be.appify.prefab.core.annotations.rest.RestEndpoint;
import be.appify.prefab.core.annotations.rest.RestEndpoints;
import be.appify.prefab.core.api.PrefabInternal;
import java.lang.annotation.Annotation;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.stream.Collectors;
import javax.annotation.processing.Messager;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.tools.Diagnostic;

/**
 * Validates that every {@code @RestEndpoint} names exactly one operation, explicitly or by inference.
 *
 * <p>An endpoint that leaves out its operation configures the only operation annotation on its own element. Reporting
 * the other cases here, independent of frontend selection, keeps a misplaced route from being silently ignored.
 */
@PrefabInternal
public final class RestEndpointValidator {
    private RestEndpointValidator() {
    }

    /**
     * Reports endpoints whose operation is missing or ambiguous, and operations that are configured twice.
     *
     * @param environment the current processing round
     * @param messager reports the compile errors
     * @return whether every declaration is valid
     */
    public static boolean validate(RoundEnvironment environment, Messager messager) {
        var elements = new LinkedHashSet<Element>(environment.getElementsAnnotatedWith(RestEndpoint.class));
        elements.addAll(environment.getElementsAnnotatedWith(RestEndpoints.class));
        var valid = true;
        for (var element : elements) {
            valid &= validate(element, messager);
        }
        return valid;
    }

    private static boolean validate(Element element, Messager messager) {
        var valid = true;
        var configured = new HashSet<String>();
        for (var endpoint : element.getAnnotationsByType(RestEndpoint.class)) {
            var operation = RestEndpointSettings.configuredOperation(endpoint, element);
            if (operation.isEmpty()) {
                messager.printMessage(Diagnostic.Kind.ERROR, unclearOperation(element), element);
                valid = false;
            } else if (!configured.add(operation.get())) {
                messager.printMessage(Diagnostic.Kind.ERROR, duplicate(element, operation.get()), element);
                valid = false;
            }
        }
        return valid;
    }

    private static String unclearOperation(Element element) {
        var declared = RestEndpointSettings.declaredOperations(element);
        var name = describe(element);
        if (declared.isEmpty()) {
            return "[@RestEndpoint] %s declares no operation annotation, so Prefab cannot tell which operation the "
                    .formatted(name)
                    + "endpoint configures. Put @RestEndpoint on the element that carries the operation annotation, "
                    + "such as @Update, or name the operation: @RestEndpoint(operation = Update.class, path = \"...\").";
        }
        var example = declared.getFirst().getSimpleName();
        return "[@RestEndpoint] %s declares several operations (%s), so Prefab cannot tell which one the endpoint "
                .formatted(name, operations(declared))
                + "configures. Name the operation on each endpoint, using one @RestEndpoint per operation: "
                + "@RestEndpoint(operation = %s.class, path = \"...\").".formatted(example);
    }

    private static String duplicate(Element element, String operation) {
        return "[@RestEndpoint] %s configures @%s more than once. Keep one @RestEndpoint per operation."
                .formatted(describe(element), operation.substring(operation.lastIndexOf('.') + 1));
    }

    private static String operations(List<Class<? extends Annotation>> declared) {
        return declared.stream().map(type -> "@" + type.getSimpleName()).collect(Collectors.joining(", "));
    }

    private static String describe(Element element) {
        return element.getKind() == ElementKind.CONSTRUCTOR
                ? "The constructor of " + element.getEnclosingElement().getSimpleName()
                : "'" + element.getSimpleName() + "'";
    }
}
