package be.appify.prefab.processor.rest.update;

import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.PathVariables;
import be.appify.prefab.processor.rest.PolymorphicMultipartParts;
import be.appify.prefab.processor.rest.RestOperationInput;
import com.palantir.javapoet.ParameterSpec;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import javax.lang.model.element.Element;

final class PolymorphicUpdateParts {
    private PolymorphicUpdateParts() {
    }

    static List<ParameterSpec> of(Map.Entry<AggregateManifest, UpdateManifest> entry, PrefabContext context) {
        var update = entry.getValue();
        var keys = update.pathParameters().stream().map(VariableManifest::name).collect(Collectors.toSet());
        var input = new RestOperationInput(update.parameters(), entry.getKey().parent().map(VariableManifest::name),
                keys, PathVariables.extractFrom(update.path()), context);
        return input.body().stream()
                .flatMap(parameter -> context.requestParameterBuilder()
                        .buildMethodParameter(parameter, Frontend.REST).stream())
                .toList();
    }

    static Optional<List<ParameterSpec>> union(PolymorphicAggregateManifest manifest,
            List<Map.Entry<AggregateManifest, UpdateManifest>> entries, PrefabContext context, boolean report) {
        var reserved = new HashSet<>(PathVariables.extractFrom(entries.getFirst().getValue().path()));
        reserved.addAll(List.of("id", "body", "request"));
        manifest.parent().map(ControllerUtil::parentPathVariable).ifPresent(reserved::add);
        var variants = entries.stream()
                .map(entry -> Map.entry((Element) entry.getValue().element(), of(entry, context)))
                .toList();
        return PolymorphicMultipartParts.union(variants, reserved, context, "update", report);
    }
}
