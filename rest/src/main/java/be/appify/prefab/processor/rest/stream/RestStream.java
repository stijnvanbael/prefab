package be.appify.prefab.processor.rest.stream;

import be.appify.prefab.core.annotations.operation.Streaming;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import com.palantir.javapoet.TypeSpec;
import java.util.List;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;

/** REST contributions for selected streaming operations. */
public final class RestStream {
    /** Adds the SSE endpoints for the selected streams. */
    public void writeController(AggregateManifest manifest, List<Operation> exposed, TypeSpec.Builder builder) {
        var writer = new StreamControllerWriter();
        exposed.stream().filter(Operation.Streaming.class::isInstance)
                .map(Operation.Streaming.class::cast)
                .forEach(stream -> {
                    var method = (ExecutableElement) stream.source();
                    if (stream.mode() == Operation.Streaming.StreamMode.PUSH) {
                        writer.addPushStreamEndpoint(manifest, builder, method, stream.publisher().orElseThrow());
                    } else if (((TypeElement) ((DeclaredType) method.getReturnType()).asElement())
                            .getQualifiedName().contentEquals("java.util.stream.Stream")) {
                        writer.addPullStreamEndpoint(manifest, builder, method, method.getAnnotation(Streaming.class));
                    } else {
                        writer.addPullFluxEndpoint(manifest, builder, method, method.getAnnotation(Streaming.class));
                    }
                });
    }

    /** Adds the SSE endpoints from the frontend-neutral operation model. */
    public void writeController(AggregateOperations aggregate, List<Operation> exposed, TypeSpec.Builder builder) {
        var writer = new StreamControllerWriter();
        exposed.stream()
                .filter(Operation.Streaming.class::isInstance)
                .map(Operation.Streaming.class::cast)
                .forEach(stream -> {
                    var method = (ExecutableElement) stream.source();
                    var annotation = method.getAnnotation(Streaming.class);
                    if (stream.mode() == Operation.Streaming.StreamMode.PUSH) {
                        writer.addPushStreamEndpoint(aggregate, builder, stream, annotation);
                    } else if (((TypeElement) ((DeclaredType) method.getReturnType()).asElement())
                            .getQualifiedName().contentEquals("java.util.stream.Stream")) {
                        writer.addPullStreamEndpoint(aggregate, builder, stream, annotation);
                    } else {
                        writer.addPullFluxEndpoint(aggregate, builder, stream, annotation);
                    }
                });
    }
}
