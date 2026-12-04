package be.appify.prefab.processor.rest.binary;

import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.validation.ContentType;
import be.appify.prefab.core.annotations.validation.FileSize;
import be.appify.prefab.core.domain.Binary;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.AnnotationManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.operation.Operation;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.TypeSpec;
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

    private static VariableManifest field(AggregateManifest manifest, Operation.Download operation) {
        return manifest.fields().stream()
                .filter(field -> field.name().equals(operation.field()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Download field '%s' not found on %s".formatted(operation.field(), manifest.simpleName())));
    }
}
