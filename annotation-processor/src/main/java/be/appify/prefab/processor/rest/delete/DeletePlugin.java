package be.appify.prefab.processor.rest.delete;

import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.rest.RestOperationPlugin;
import be.appify.prefab.processor.observation.ObservationCodeWriter;
import com.palantir.javapoet.TypeSpec;
import java.util.Optional;
import javax.lang.model.element.ExecutableElement;

/**
 * Prefab plugin that generates delete service methods based on the @Delete annotation.
 */
public class DeletePlugin extends RestOperationPlugin {
    private final DeleteServiceWriter serviceWriter = new DeleteServiceWriter();

    /** Creates a new instance of DeletePlugin. */
    public DeletePlugin() {
    }

    @Override
    public void writeService(AggregateManifest manifest, TypeSpec.Builder builder) {
        var context = context();
        typeDelete(manifest).ifPresentOrElse(ignored ->
                        builder.addMethod(ObservationCodeWriter.serviceMethod(context,
                                serviceWriter.deleteMethod(manifest), manifest.simpleName())),
                () -> deleteMethod(manifest, context).ifPresent(method ->
                        builder.addMethod(ObservationCodeWriter.serviceMethod(context,
                                serviceWriter.deleteMethod(manifest, method), manifest.simpleName()))));
    }

    @Override
    public void writePolymorphicService(PolymorphicAggregateManifest manifest, TypeSpec.Builder builder) {
        manifest.annotationsOfType(Delete.class).stream().findFirst().ifPresent(ignored ->
                builder.addMethod(ObservationCodeWriter.serviceMethod(context(),
                        serviceWriter.deleteMethodForPolymorphic(manifest), manifest.simpleName())));
    }

    private Optional<Delete> typeDelete(ClassManifest manifest) {
        return manifest.annotationsOfType(Delete.class)
                .stream()
                .findFirst();
    }

    private Optional<ExecutableElement> deleteMethod(ClassManifest manifest, PrefabContext context) {
        var deleteMethods = manifest.methodsWith(Delete.class)
                .stream()
                .toList();
        if (deleteMethods.size() > 1) {
            context.logError("[@Delete] " + deleteMethods.get(1).getSimpleName() + ": only one @Delete method is allowed per aggregate.\n"
                    + "Suggested fix: remove @Delete from all but one method.",
                    deleteMethods.get(1));
        }
        return deleteMethods.stream()
                .peek(method -> {
                    if (!method.getParameters().isEmpty()) {
                        context.logError("[@Delete] " + method.getSimpleName() + ": @Delete method must not have parameters.\n"
                                + "Suggested fix: remove all parameters from this method.",
                                method);
                    }
                })
                .findFirst();
    }
}
