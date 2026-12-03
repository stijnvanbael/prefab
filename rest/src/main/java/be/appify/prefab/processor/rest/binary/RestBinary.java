package be.appify.prefab.processor.rest.binary;

import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.validation.ContentType;
import be.appify.prefab.core.annotations.validation.FileSize;
import be.appify.prefab.core.domain.Binary;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.AnnotationManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.rest.ControllerUtil;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.TypeSpec;
import java.util.List;
import java.util.Optional;
import org.springframework.web.multipart.MultipartFile;

/** REST contributions for binary uploads and selected aggregate download operations. */
public final class RestBinary {
    private final PrefabContext context;
    private final BinaryControllerWriter controller = new BinaryControllerWriter();
    private final BinaryTestClientWriter client = new BinaryTestClientWriter();

    /** Creates the REST binary contributor. */
    public RestBinary(PrefabContext context) {
        this.context = context;
    }

    /**
     * Builds the multipart controller parameter for a binary input.
     *
     * @param parameter the source parameter
     * @return the constrained multipart parameter, or empty for a non-binary input
     */
    public static Optional<ParameterSpec> requestMethodParameter(VariableManifest parameter) {
        if (!parameter.type().is(Binary.class)) {
            return Optional.empty();
        }
        var constraints = parameter.annotations().stream()
                .filter(annotation -> annotation.type().is(ContentType.class) || annotation.type().is(FileSize.class))
                .map(AnnotationManifest::asSpec)
                .toList();
        return Optional.of(ParameterSpec.builder(MultipartFile.class, parameter.name())
                .addAnnotations(constraints)
                .build());
    }

    /**
     * Adds the controller method for one selected download.
     *
     * @param manifest the aggregate
     * @param operation the selected download operation
     * @param builder the controller builder
     */
    public void writeController(AggregateManifest manifest, Operation.Download operation, TypeSpec.Builder builder) {
        if (manifest.annotationsOfType(GetById.class).isEmpty()) {
            context.logError(
                    "[@Download] field '%s' on %s requires the aggregate to be annotated with @GetById"
                            .formatted(operation.field(), manifest.simpleName()),
                    manifest.element());
            return;
        }
        builder.addMethod(controller.downloadMethod(manifest, field(manifest, operation)));
    }

    /** Adds selected download controller methods from the frontend-neutral operation model. */
    public void writeController(
            AggregateOperations aggregate,
            List<Operation> exposed,
            TypeSpec.Builder builder
    ) {
        var downloads = exposed.stream()
                .filter(Operation.Download.class::isInstance)
                .map(Operation.Download.class::cast)
                .toList();
        if (downloads.isEmpty()) {
            return;
        }
        if (exposed.stream().noneMatch(Operation.GetById.class::isInstance)) {
            var message = aggregate.source().getAnnotation(GetById.class) == null
                    ? "[@Download] field '%s' on %s requires the aggregate to be annotated with @GetById"
                    .formatted(downloads.getFirst().field(), aggregate.simpleName())
                    : "[@Download] field '%s' on %s requires an exposed @GetById operation"
                    .formatted(downloads.getFirst().field(), aggregate.simpleName());
            context.logError(
                    message,
                    aggregate.source());
            return;
        }
        downloads.stream()
                .map(operation -> controller.downloadMethod(aggregate, operation))
                .forEach(builder::addMethod);
    }

    /**
     * Adds the test-client method for one selected download.
     *
     * @param manifest the aggregate
     * @param operation the selected download operation
     * @param builder the test-client builder
     */
    public void writeClient(AggregateManifest manifest, Operation.Download operation, TypeSpec.Builder builder) {
        builder.addMethod(client.downloadMethod(manifest, field(manifest, operation)));
    }

    /** Adds selected download test-client methods from the frontend-neutral operation model. */
    public void writeClient(AggregateOperations aggregate, List<Operation> exposed, TypeSpec.Builder builder) {
        exposed.stream()
                .filter(Operation.Download.class::isInstance)
                .map(Operation.Download.class::cast)
                .map(operation -> client.downloadMethod(aggregate, operation))
                .forEach(builder::addMethod);
    }

    private static VariableManifest field(AggregateManifest manifest, Operation.Download operation) {
        return manifest.fields().stream()
                .filter(field -> field.name().equals(operation.field()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Download field '%s' not found on %s".formatted(operation.field(), manifest.simpleName())));
    }
}
