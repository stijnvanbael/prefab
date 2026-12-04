package be.appify.prefab.processor.rest.stream;

import be.appify.prefab.core.annotations.operation.Streaming;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.PrefabPlugin;
import com.palantir.javapoet.TypeName;
import com.palantir.javapoet.TypeSpec;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Generates shared publisher and service support for methods annotated with {@link Streaming}.
 *
 * <p>Two models are supported:
 * <ul>
 *   <li><strong>Pull model</strong>: an instance method on the aggregate returning
 *       {@code java.util.stream.Stream<T>} or {@code reactor.core.publisher.Flux<T>}.</li>
 *   <li><strong>Push model</strong>: an instance {@code @EventHandler @ByReference} method also
 *       annotated with {@code @Streaming}.</li>
 * </ul>
 */
public class StreamPlugin implements PrefabPlugin {

    private StreamServiceWriter serviceWriter;
    private StreamPublisherWriter publisherWriter;

    /** Creates a new instance of StreamPlugin. */
    public StreamPlugin() {
    }

    @Override
    public void initContext(PrefabContext context) {
        this.serviceWriter = new StreamServiceWriter(context);
        this.publisherWriter = new StreamPublisherWriter(context);
    }

    @Override
    public void writeService(AggregateManifest manifest, TypeSpec.Builder builder) {
        serviceWriter.writePushServiceMethods(manifest, builder);
    }

    @Override
    public Set<TypeName> getServiceDependencies(AggregateManifest manifest) {
        if (!serviceWriter.pushStreamMethods(manifest).isEmpty()) {
            return Set.of(StreamPublisherWriter.streamPublisherClassName(manifest));
        }
        return Collections.emptySet();
    }

    @Override
    public void writeAdditionalFiles(List<AggregateManifest> manifests) {
        manifests.stream()
                .filter(manifest -> !serviceWriter.pushStreamMethods(manifest).isEmpty())
                .forEach(publisherWriter::writeStreamPublisher);
    }

}
