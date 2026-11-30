package be.appify.prefab.processor.rest.stream;

import be.appify.prefab.core.annotations.OutputTarget;
import be.appify.prefab.core.stream.StreamPublisher;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.FileOutput;
import be.appify.prefab.processor.OutputTargetFileOutput;
import be.appify.prefab.processor.PrefabContext;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.TypeSpec;
import javax.lang.model.element.Modifier;
import org.springframework.stereotype.Component;

/** Generates the {@code {Aggregate}StreamPublisher} component for the push model. */
class StreamPublisherWriter {

    private final FileOutput fileWriter;

    StreamPublisherWriter(PrefabContext context) {
        this.fileWriter = new OutputTargetFileOutput(context, "application", OutputTarget.MAIN);
    }

    /**
     * Generates a {@code @Component} that extends {@link StreamPublisher}. The service publishes to it and every
     * frontend subscribes to it, so no transport type appears in the application layer.
     *
     * @param manifest the aggregate class manifest
     */
    void writeStreamPublisher(ClassManifest manifest) {
        fileWriter.setOriginatingElements(manifest.type().asElement());
        var publisherName = streamPublisherSimpleName(manifest);
        var typeSpec = TypeSpec.classBuilder(publisherName)
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(Component.class)
                .superclass(StreamPublisher.class)
                .build();
        fileWriter.writeFile(manifest.packageName(), publisherName, typeSpec);
    }

    static String streamPublisherSimpleName(ClassManifest manifest) {
        return "%sStreamPublisher".formatted(manifest.simpleName());
    }

    static ClassName streamPublisherClassName(ClassManifest manifest) {
        return ClassName.get(
                "%s.application".formatted(manifest.packageName()),
                streamPublisherSimpleName(manifest));
    }
}
