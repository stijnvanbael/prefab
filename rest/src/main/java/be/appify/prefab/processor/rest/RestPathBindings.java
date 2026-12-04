package be.appify.prefab.processor.rest;

import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.VariableManifest;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import javax.lang.model.element.ExecutableElement;

/**
 * Validates the operation parameters used to bind REST route placeholders.
 */
public final class RestPathBindings {
    private RestPathBindings() {
    }

    /**
     * Checks route bindings against the parameters of one operation.
     *
     * @param context                    the processor context
     * @param operation                  the annotated operation or factory
     * @param placeholders               the operation-specific route placeholders
     * @param reservedPlaceholders       framework-provided placeholders already present on the route
     * @param operationName              the operation annotation name for diagnostics
     * @param allowUnboundPlaceholders   whether route-only placeholders may be supplied outside the operation
     * @param allowSingleStringValueType whether single-value wrappers around strings are supported
     * @param report                     whether to report invalid bindings
     * @return whether every placeholder has a supported binding
     */
    public static boolean validate(
            PrefabContext context,
            ExecutableElement operation,
            Set<String> placeholders,
            Set<String> reservedPlaceholders,
            String operationName,
            boolean allowUnboundPlaceholders,
            boolean allowSingleStringValueType,
            boolean report
    ) {
        return validate(
                context, List.of(operation), placeholders, reservedPlaceholders, operationName,
                allowUnboundPlaceholders, allowSingleStringValueType, report);
    }

    /**
     * Checks route bindings against parameters contributed by more than one operation.
     *
     * @param context                    the processor context
     * @param operations                 the annotated operations or factories
     * @param placeholders               the operation-specific route placeholders
     * @param reservedPlaceholders       framework-provided placeholders already present on the route
     * @param operationName              the operation annotation name for diagnostics
     * @param allowUnboundPlaceholders   whether route-only placeholders may be supplied outside the operation
     * @param allowSingleStringValueType whether single-value wrappers around strings are supported
     * @param report                     whether to report invalid bindings
     * @return whether every placeholder has a supported binding
     */
    public static boolean validate(
            PrefabContext context,
            List<? extends ExecutableElement> operations,
            Set<String> placeholders,
            Set<String> reservedPlaceholders,
            String operationName,
            boolean allowUnboundPlaceholders,
            boolean allowSingleStringValueType,
            boolean report
    ) {
        var parameters = operations.stream()
                .flatMap(operation -> operation.getParameters().stream())
                .map(parameter -> VariableManifest.of(parameter, context.processingEnvironment()))
                .collect(Collectors.groupingBy(VariableManifest::name));
        var diagnosticElement = operations.getFirst();
        var valid = true;
        for (var placeholder : placeholders) {
            if (reservedPlaceholders.contains(placeholder)) {
                if (report) {
                    context.logError(
                            "REST " + operationName + " route placeholder '{" + placeholder
                                    + "}' conflicts with a path variable already supplied by Prefab.",
                            diagnosticElement);
                }
                valid = false;
                continue;
            }
            var matchingParameters = parameters.get(placeholder);
            if (matchingParameters == null) {
                if (allowUnboundPlaceholders) {
                    continue;
                }
                if (report) {
                    context.logError(
                            "REST " + operationName + " route placeholder '{" + placeholder
                                    + "}' must match an operation parameter typed String.",
                            diagnosticElement);
                }
                valid = false;
            } else if (matchingParameters.stream()
                    .anyMatch(parameter -> !isStringPathParameter(parameter, allowSingleStringValueType))) {
                var parameter = matchingParameters.stream()
                        .filter(candidate -> !isStringPathParameter(candidate, allowSingleStringValueType))
                        .findFirst()
                        .orElseThrow();
                if (report) {
                    var expectedType = allowSingleStringValueType
                            ? "String or a single-String value type"
                            : "String";
                    context.logError(
                            "REST " + operationName + " route placeholder '{" + placeholder
                                    + "}' must match a parameter typed " + expectedType + ", but found "
                                    + parameter.type().simpleName() + ".", diagnosticElement);
                }
                valid = false;
            }
        }
        return valid;
    }

    private static boolean isStringPathParameter(
            VariableManifest parameter,
            boolean allowSingleStringValueType
    ) {
        return parameter.type().is(String.class)
                || (allowSingleStringValueType
                && parameter.type().isSingleValueType()
                && parameter.type().fields().getFirst().type().is(String.class));
    }
}
