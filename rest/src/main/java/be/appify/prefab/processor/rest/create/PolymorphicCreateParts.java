package be.appify.prefab.processor.rest.create;

import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.PathVariables;
import be.appify.prefab.processor.rest.PolymorphicMultipartParts;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import com.palantir.javapoet.ParameterSpec;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Element;

final class PolymorphicCreateParts {
    private PolymorphicCreateParts() {
    }

    static List<ParameterSpec> of(Map.Entry<AggregateManifest, ExecutableElement> entry, PrefabContext context) {
        var parent = CreateServiceWriter.parentFieldName(entry.getKey());
        var paths = PathVariables.extractFrom(RestEndpointSettings.resolve(entry.getValue(), Create.class).path());
        return entry.getValue().getParameters().stream()
                .map(parameter -> VariableManifest.of(parameter, context.processingEnvironment()))
                .filter(parameter -> parent.map(name -> !name.equals(parameter.name())).orElse(true))
                .filter(parameter -> !paths.contains(parameter.name()))
                .flatMap(parameter -> context.requestParameterBuilder()
                        .buildMethodParameter(parameter, Frontend.REST).stream())
                .toList();
    }

    static Optional<List<ParameterSpec>> union(PolymorphicAggregateManifest manifest,
            List<Map.Entry<AggregateManifest, ExecutableElement>> entries, PrefabContext context, boolean report) {
        var reserved = new HashSet<>(PathVariables.extractFrom(
                RestEndpointSettings.resolve(entries.getFirst().getValue(), Create.class).path()));
        reserved.addAll(List.of("body", "request"));
        manifest.parent().map(ControllerUtil::parentPathVariable).ifPresent(reserved::add);
        var variants = entries.stream()
                .map(entry -> Map.entry((Element) entry.getValue(), of(entry, context)))
                .toList();
        return PolymorphicMultipartParts.union(variants, reserved, context, "create", report);
    }
}
