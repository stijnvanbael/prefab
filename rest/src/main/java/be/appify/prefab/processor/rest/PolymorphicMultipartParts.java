package be.appify.prefab.processor.rest;

import be.appify.prefab.processor.PrefabContext;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.ParameterSpec;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.lang.model.element.Element;
import org.springframework.web.multipart.MultipartFile;

/** Validates the shared multipart parameters of a polymorphic REST endpoint. */
public final class PolymorphicMultipartParts {
    private PolymorphicMultipartParts() {
    }

    /**
     * Returns the ordered union of compatible parts, or reports an invalid part.
     *
     * @param variants source operations and their multipart parameters
     * @param reserved names already used by the endpoint
     * @param context processing context
     * @param operation operation name for diagnostics
     * @param report whether to report an error
     * @return the ordered parts, or empty when incompatible
     */
    public static Optional<List<ParameterSpec>> union(
            List<Map.Entry<Element, List<ParameterSpec>>> variants,
            Set<String> reserved,
            PrefabContext context,
            String operation,
            boolean report
    ) {
        var parts = new LinkedHashMap<String, ParameterSpec>();
        for (var variant : variants) {
            for (var part : variant.getValue()) {
                var previous = parts.putIfAbsent(part.name(), part);
                if (!part.type().equals(ClassName.get(MultipartFile.class))
                        || reserved.contains(part.name())
                        || previous != null && (!previous.type().equals(part.type())
                        || !previous.annotations().equals(part.annotations()))) {
                    if (report) {
                        context.logError("Polymorphic REST " + operation + " multipart part '" + part.name()
                                + "' must be a uniquely named file with identical constraints in each variant.",
                                variant.getKey());
                    }
                    return Optional.empty();
                }
            }
        }
        return Optional.of(List.copyOf(parts.values()));
    }
}
