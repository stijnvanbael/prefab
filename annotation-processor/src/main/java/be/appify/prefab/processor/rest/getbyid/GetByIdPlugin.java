package be.appify.prefab.processor.rest.getbyid;

import be.appify.prefab.core.annotations.rest.GetById;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.rest.ExposureResolver;
import be.appify.prefab.processor.rest.RestOperationPlugin;
import be.appify.prefab.processor.observation.ObservationCodeWriter;
import com.palantir.javapoet.TypeSpec;
import java.util.Optional;
import javax.lang.model.element.TypeElement;

/**
 * Prefab plugin that generates getById controller, service, and test client methods based on the @GetById annotation.
 */
public class GetByIdPlugin extends RestOperationPlugin {
    private final GetByIdControllerWriter controllerWriter = new GetByIdControllerWriter();
    private final GetByIdServiceWriter serviceWriter = new GetByIdServiceWriter();
    private final GetByIdTestClientWriter testClientWriter = new GetByIdTestClientWriter();

    /** Creates a new instance of GetByIdPlugin. */
    public GetByIdPlugin() {
    }

    @Override
    public void writeController(AggregateManifest manifest, TypeSpec.Builder builder) {
        getByIdAnnotation(manifest)
                .filter(getById -> ExposureResolver.isExposed(context(), (TypeElement) manifest.element(), getById.exposure(), getById.frontends()))
                .ifPresent(getById -> builder.addMethod(controllerWriter.getByIdMethod(manifest, getById)));
    }

    @Override
    public void writeService(AggregateManifest manifest, TypeSpec.Builder builder) {
        getByIdAnnotation(manifest).ifPresent(ignored ->
                builder.addMethod(ObservationCodeWriter.serviceMethod(context(),
                        serviceWriter.getByIdMethod(manifest), manifest.simpleName())));
    }

    @Override
    public void writePolymorphicService(PolymorphicAggregateManifest manifest, TypeSpec.Builder builder) {
        manifest.annotationsOfType(GetById.class).stream().findFirst().ifPresent(ignored ->
                builder.addMethod(ObservationCodeWriter.serviceMethod(context(),
                        serviceWriter.getByIdMethod(manifest), manifest.simpleName())));
    }

    @Override
    public void writePolymorphicController(PolymorphicAggregateManifest manifest, TypeSpec.Builder builder) {
        manifest.annotationsOfType(GetById.class).stream().findFirst()
                .filter(getById -> ExposureResolver.isExposed(
                        context(), (TypeElement) manifest.type().asElement(), getById.exposure(), getById.frontends()))
                .ifPresent(getById -> builder.addMethod(controllerWriter.getByIdMethod(manifest, getById)));
    }

    @Override
    public void writeTestClient(AggregateManifest manifest, TypeSpec.Builder builder) {
        getByIdAnnotation(manifest)
                .filter(getById -> ExposureResolver.isExposed(
                        context(), (TypeElement) manifest.element(), getById.exposure(), getById.frontends()))
                .ifPresent(ignored -> builder.addMethod(testClientWriter.getByIdMethod(manifest)));
    }

    @Override
    public void writePolymorphicTestClient(PolymorphicAggregateManifest manifest, TypeSpec.Builder builder) {
        manifest.annotationsOfType(GetById.class).stream().findFirst()
                .filter(getById -> ExposureResolver.isExposed(
                        context(), (TypeElement) manifest.type().asElement(), getById.exposure(), getById.frontends()))
                .ifPresent(ignored -> builder.addMethod(testClientWriter.getByIdMethodForPolymorphic(manifest)));
    }

    private Optional<GetById> getByIdAnnotation(ClassManifest manifest) {
        return manifest.annotationsOfType(GetById.class)
                .stream()
                .findFirst();
    }
}
