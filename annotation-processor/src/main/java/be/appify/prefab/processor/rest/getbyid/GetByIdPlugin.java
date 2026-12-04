package be.appify.prefab.processor.rest.getbyid;

import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.rest.RestOperationPlugin;
import be.appify.prefab.processor.observation.ObservationCodeWriter;
import com.palantir.javapoet.TypeSpec;
import java.util.Optional;

/**
 * Prefab plugin that generates service methods based on the @GetById annotation.
 */
public class GetByIdPlugin extends RestOperationPlugin {
    private final GetByIdServiceWriter serviceWriter = new GetByIdServiceWriter();

    /** Creates a new instance of GetByIdPlugin. */
    public GetByIdPlugin() {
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

    private Optional<GetById> getByIdAnnotation(ClassManifest manifest) {
        return manifest.annotationsOfType(GetById.class)
                .stream()
                .findFirst();
    }
}
