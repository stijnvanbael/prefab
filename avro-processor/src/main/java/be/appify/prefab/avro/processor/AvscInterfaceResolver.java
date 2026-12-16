package be.appify.prefab.avro.processor;

import be.appify.prefab.core.annotations.AvscInterface;
import be.appify.prefab.processor.error.NameSuggestions;
import com.palantir.javapoet.ClassName;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.annotation.processing.Messager;
import javax.lang.model.element.Element;
import javax.tools.Diagnostic;
import org.apache.avro.Schema;

/**
 * Resolves {@link AvscInterface} declarations against the named types of one {@code @Avsc} contract.
 *
 * <p>An explicit namespace matches exactly. A blank namespace first matches a type without namespace
 * and otherwise the only named type with that name, whatever its namespace.
 */
final class AvscInterfaceResolver {

    private final Map<String, Schema> namedTypes;
    private final Messager messager;
    private final Element contract;

    AvscInterfaceResolver(Map<String, Schema> namedTypes, Messager messager, Element contract) {
        this.namedTypes = namedTypes;
        this.messager = messager;
        this.contract = contract;
    }

    /** An {@code @AvscInterface} declaration with its interface resolved. */
    record Mapping(String namespace, String name, ClassName type) {
        static Mapping of(AvscInterface annotation, ClassName type) {
            return new Mapping(annotation.namespace(), annotation.name(), type);
        }

        private boolean hasNamespace() {
            return !namespace.isBlank();
        }

        private String display() {
            return hasNamespace() ? namespace + "." + name : name;
        }
    }

    /**
     * Resolves every mapping to the full name of the type it applies to.
     *
     * <p>Ambiguous mappings are reported as errors on the contract; mappings that match nothing as warnings,
     * unless {@code reportUnmatched} is false (the schemas could not all be read, so a match may be missing).
     *
     * @param mappings the declared mappings
     * @param reportUnmatched whether mappings without a matching type are reported
     * @return the interfaces to implement, by full Avro name
     */
    Map<String, List<ClassName>> resolve(List<Mapping> mappings, boolean reportUnmatched) {
        var resolved = new LinkedHashMap<String, List<ClassName>>();
        for (var mapping : mappings) {
            var fullName = fullNameOf(mapping, reportUnmatched);
            fullName.ifPresent(key -> resolved.computeIfAbsent(key, ignored -> new ArrayList<>()).add(mapping.type()));
        }
        return resolved;
    }

    private Optional<String> fullNameOf(Mapping mapping, boolean reportUnmatched) {
        if (mapping.hasNamespace()) {
            return exact(mapping, mapping.display(), reportUnmatched);
        }
        if (namedTypes.containsKey(mapping.name())) {
            return Optional.of(mapping.name());
        }
        var candidates = namedTypes.values().stream()
                .filter(schema -> schema.getName().equals(mapping.name()))
                .map(Schema::getFullName)
                .toList();
        return switch (candidates.size()) {
            case 0 -> unmatched(mapping, reportUnmatched);
            case 1 -> Optional.of(candidates.getFirst());
            default -> ambiguous(mapping, candidates);
        };
    }

    private Optional<String> exact(Mapping mapping, String fullName, boolean reportUnmatched) {
        return namedTypes.containsKey(fullName) ? Optional.of(fullName) : unmatched(mapping, reportUnmatched);
    }

    private Optional<String> ambiguous(Mapping mapping, List<String> candidates) {
        messager.printMessage(Diagnostic.Kind.ERROR,
                "@AvscInterface(name = \"%s\") is ambiguous: %d named types have that name (%s). "
                        .formatted(mapping.name(), candidates.size(), String.join(", ", candidates))
                        + "Specify namespace = ... to choose between them.",
                contract);
        return Optional.empty();
    }

    private Optional<String> unmatched(Mapping mapping, boolean reportUnmatched) {
        if (reportUnmatched) {
            var message = "@AvscInterface(name = \"%s\", namespace = \"%s\") matches no named type in the schemas of this contract, "
                    .formatted(mapping.name(), mapping.namespace())
                    + "so %s is not implemented by any generated type.".formatted(mapping.type().simpleName());
            messager.printMessage(Diagnostic.Kind.WARNING, hint(mapping, message), contract);
        }
        return Optional.empty();
    }

    private String hint(Mapping mapping, String message) {
        return NameSuggestions.withHint(message, mapping.display(), hintCandidates(mapping));
    }

    /** Suggests the types that share the name when the namespace is wrong, as the name is then the likely right part. */
    private List<String> hintCandidates(Mapping mapping) {
        if (!mapping.hasNamespace()) {
            return namedTypes.values().stream().map(Schema::getName).distinct().toList();
        }
        var sameName = namedTypes.values().stream()
                .filter(schema -> schema.getName().equals(mapping.name()))
                .map(Schema::getFullName)
                .toList();
        return sameName.isEmpty() ? List.copyOf(namedTypes.keySet()) : sameName;
    }
}
