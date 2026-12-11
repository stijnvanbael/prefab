package be.appify.prefab.processor.rest.autocomplete;

import be.appify.prefab.core.annotations.operation.Autocomplete;
import be.appify.prefab.core.service.InputLimits;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.observation.ObservationCodeWriter;
import be.appify.prefab.processor.rest.RestOperationPlugin;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.TypeName;
import com.palantir.javapoet.TypeSpec;
import java.util.Set;

/**
 * Prefab plugin that contributes repository autocomplete methods for fields annotated with @Autocomplete.
 */
public class AutocompletePlugin extends RestOperationPlugin {

    private final AutocompleteServiceWriter serviceWriter = new AutocompleteServiceWriter();
    private final AutocompleteRepositoryWriter repositoryWriter = new AutocompleteRepositoryWriter();

    @Override
    public Set<TypeName> getServiceDependencies(AggregateManifest manifest) {
        return manifest.fields().stream().anyMatch(field -> field.hasAnnotation(Autocomplete.class))
                ? Set.of(ClassName.get(InputLimits.class))
                : Set.of();
    }

    @Override
    public void writeService(AggregateManifest manifest, TypeSpec.Builder builder) {
        serviceWriter.autocompleteMethods(manifest).stream()
                .map(method -> ObservationCodeWriter.serviceMethod(context(), method, manifest.simpleName()))
                .forEach(builder::addMethod);
    }

    @Override
    public void writeRepository(AggregateManifest manifest, TypeSpec.Builder builder) {
        repositoryWriter.autocompleteMethods(manifest).forEach(builder::addMethod);
    }

}
