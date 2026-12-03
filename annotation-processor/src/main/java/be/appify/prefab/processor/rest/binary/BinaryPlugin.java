package be.appify.prefab.processor.rest.binary;

import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.domain.Binary;
import be.appify.prefab.core.domain.BinaryUpload;
import be.appify.prefab.core.spring.StorageService;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.PrefabPlugin;
import be.appify.prefab.processor.VariableManifest;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.TypeName;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/** Plugin to handle Binary fields in Prefab. */
public class BinaryPlugin implements PrefabPlugin {
    /** Creates a new instance of BinaryPlugin. */
    public BinaryPlugin() {
    }

    @Override
    public Optional<ParameterSpec> requestBodyParameter(VariableManifest parameter) {
        if (parameter.type().is(Binary.class)) {
            return Optional.of(ParameterSpec.builder(BinaryUpload.class, parameter.name())
                    .addAnnotation(JsonIgnore.class)
                    .build());
        } else {
            return Optional.empty();
        }
    }

    @Override
    public Optional<CodeBlock> mapRequestParameter(VariableManifest parameter) {
        if (parameter.type().is(Binary.class)) {
            return Optional.of(CodeBlock.of("storageService.store(request.$N())", parameter.name()));
        } else {
            return Optional.empty();
        }
    }

    @Override
    public Set<TypeName> getServiceDependencies(AggregateManifest classManifest) {
        if (classManifest.fields().stream().anyMatch(f -> f.type().is(Binary.class))
                || hasBinaryOperationParameter(classManifest)) {
            return Set.of(ClassName.get(StorageService.class));
        }
        return Collections.emptySet();
    }

    private static boolean hasBinaryOperationParameter(AggregateManifest manifest) {
        return Stream.of(manifest.constructorsWith(Create.class), manifest.staticMethodsWith(Create.class),
                        manifest.methodsWith(Update.class))
                .flatMap(List::stream)
                .flatMap(operation -> operation.getParameters().stream())
                .map(parameter -> VariableManifest.of(parameter, manifest.processingEnvironment()))
                .anyMatch(parameter -> parameter.type().is(Binary.class));
    }

    @Override
    public Set<TypeName> getPolymorphicServiceDependencies(PolymorphicAggregateManifest manifest) {
        return manifest.subtypes().stream().anyMatch(subtype -> !getServiceDependencies(subtype).isEmpty())
                ? Set.of(ClassName.get(StorageService.class))
                : Collections.emptySet();
    }

}
