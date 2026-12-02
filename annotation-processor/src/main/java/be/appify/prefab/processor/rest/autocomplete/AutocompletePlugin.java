package be.appify.prefab.processor.rest.autocomplete;

import be.appify.prefab.core.annotations.Exposure;
import be.appify.prefab.core.annotations.rest.Autocomplete;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.observation.ObservationCodeWriter;
import be.appify.prefab.processor.rest.ExposureResolver;
import be.appify.prefab.processor.rest.RestOperationPlugin;
import com.palantir.javapoet.TypeSpec;
import javax.lang.model.element.TypeElement;

/**
 * Prefab plugin that contributes repository autocomplete methods for fields annotated with @Autocomplete.
 */
public class AutocompletePlugin extends RestOperationPlugin {

    private final AutocompleteControllerWriter controllerWriter = new AutocompleteControllerWriter();
    private final AutocompleteServiceWriter serviceWriter = new AutocompleteServiceWriter();
    private final AutocompleteRepositoryWriter repositoryWriter = new AutocompleteRepositoryWriter();
    private final AutocompleteTestClientWriter testClientWriter = new AutocompleteTestClientWriter();

    @Override
    public void writeController(AggregateManifest manifest, TypeSpec.Builder builder) {
        controllerWriter.autocompleteMethods(manifest, annotation -> isExposed(manifest, annotation))
                .forEach(builder::addMethod);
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

    @Override
    public void writeTestClient(AggregateManifest manifest, TypeSpec.Builder builder) {
        testClientWriter.autocompleteMethods(manifest, annotation -> isExposed(manifest, annotation))
                .forEach(builder::addMethod);
    }

    private boolean isExposed(ClassManifest manifest, Autocomplete annotation) {
        return ExposureResolver.isExposed(
                context(), (TypeElement) manifest.element(), Exposure.INHERIT, annotation.frontends());
    }
}
