package be.appify.prefab.thymeleaf;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Maps Bean Validation violations to the inputs of a form. A violation of a request record names its property
 * ({@code lines[0].sku}); a violation raised by a validated service call names the method and parameter first
 * ({@code create.request.name}), which is dropped, so both lead to the same input.
 */
final class FormErrors {
    private FormErrors() {
    }

    static Map<String, List<String>> of(Collection<? extends ConstraintViolation<?>> violations) {
        var errors = new LinkedHashMap<String, List<String>>();
        violations.forEach(violation -> errors
                .computeIfAbsent(pathOf(violation.getPropertyPath()), ignored -> new ArrayList<>())
                .add(violation.getMessage()));
        return errors;
    }

    static String pathOf(Path path) {
        var out = new StringBuilder();
        for (var node : path) {
            switch (node.getKind()) {
                case PROPERTY -> {
                    if (node.isInIterable() && node.getIndex() != null) {
                        out.append('[').append(node.getIndex()).append(']');
                    }
                    if (!out.isEmpty()) {
                        out.append('.');
                    }
                    out.append(node.getName());
                }
                case CONTAINER_ELEMENT -> {
                    if (node.getIndex() != null) {
                        out.append('[').append(node.getIndex()).append(']');
                    }
                }
                default -> {
                    // method, parameter and bean nodes of a validated call are not part of the form
                }
            }
        }
        return out.toString();
    }
}
