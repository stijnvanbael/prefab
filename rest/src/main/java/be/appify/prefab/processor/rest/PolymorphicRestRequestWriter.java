package be.appify.prefab.processor.rest;

import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.BuilderWriter;
import be.appify.prefab.processor.FileOutput;
import be.appify.prefab.processor.OutputTargetFileOutput;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.rest.update.UpdateManifest;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.TypeSpec;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;

/** Generates REST request unions that keep route-bound values out of the HTTP body. */
public final class PolymorphicRestRequestWriter {
    private final PrefabContext context;
    private final FileOutput fileOutput;

    /** Creates a writer for frontend-specific polymorphic request types. */
    public PolymorphicRestRequestWriter(PrefabContext context) {
        this.context = context;
        this.fileOutput = new OutputTargetFileOutput(context, "infrastructure.http",
                be.appify.prefab.core.annotations.OutputTarget.MAIN);
    }

    /** Writes a REST request union for selected polymorphic creates. */
    public ClassName writeCreate(
            PolymorphicAggregateManifest manifest,
            String name,
            List<Map.Entry<AggregateManifest, ExecutableElement>> variants
    ) {
        var records = variants.stream()
                .map(variant -> {
                    var pathVariables = PathVariables.extractFrom(
                            RestEndpointSettings.resolve(variant.getValue(), Create.class).path());
                    var parentName = be.appify.prefab.processor.rest.create.CreateServiceWriter
                            .parentFieldName(variant.getKey());
                    var fields = variant.getValue().getParameters().stream()
                            .map(parameter -> VariableManifest.of(parameter, context.processingEnvironment()))
                            .filter(parameter -> parentName.map(parent -> !parent.equals(parameter.name())).orElse(true))
                            .filter(parameter -> !pathVariables.contains(parameter.name()))
                            .flatMap(parameter -> context.requestParameterBuilder().buildBodyParameter(parameter)
                                    .or(() -> context.requestParameterBuilder().buildMethodParameter(parameter, Frontend.REST))
                                    .stream())
                            .toList();
                    return new Variant("Create" + leafName(variant.getKey().simpleName()) + "Request", fields);
                })
                .toList();
        return write(manifest, name, records, variants.stream().map(entry -> entry.getKey().type().asElement()));
    }

    /** Writes a REST request union for selected polymorphic updates. */
    public ClassName writeUpdate(
            PolymorphicAggregateManifest manifest,
            String name,
            String operationName,
            List<Map.Entry<AggregateManifest, UpdateManifest>> variants
    ) {
        var records = variants.stream()
                .map(variant -> new Variant(
                        leafName(variant.getKey().simpleName()) + capitalize(operationName) + "Request",
                        variant.getValue().parameters().stream()
                                .filter(parameter -> variant.getKey().parent().map(VariableManifest::name)
                                        .map(parent -> !parent.equals(parameter.name())).orElse(true))
                                .filter(parameter -> !PathVariables.extractFrom(variant.getValue().path())
                                        .contains(parameter.name()))
                                .flatMap(parameter -> context.requestParameterBuilder().buildBodyParameter(parameter)
                                        .or(() -> context.requestParameterBuilder().buildMethodParameter(parameter, Frontend.REST))
                                        .stream())
                                .toList()))
                .toList();
        return write(manifest, name, records, variants.stream().map(entry -> entry.getKey().type().asElement()));
    }

    private ClassName write(
            PolymorphicAggregateManifest manifest,
            String name,
            List<Variant> variants,
            Stream<? extends TypeElement> subtypeTypes
    ) {
        var typeName = ClassName.get(manifest.packageName() + ".infrastructure.http", name);
        var typeInfo = ClassName.get("com.fasterxml.jackson.annotation", "JsonTypeInfo");
        var builder = TypeSpec.interfaceBuilder(name)
                .addModifiers(Modifier.PUBLIC, Modifier.SEALED)
                .addAnnotation(AnnotationSpec.builder(typeInfo)
                        .addMember("use", "$T.Id.NAME", typeInfo)
                        .addMember("property", "$S", "type")
                        .build());
        var originatingElements = Stream.concat(Stream.of(manifest.type().asElement()), subtypeTypes)
                .toArray(TypeElement[]::new);
        fileOutput.setOriginatingElements(originatingElements);
        variants.forEach(variant -> {
            var variantType = typeName.nestedClass(variant.name());
            builder.addPermittedSubclass(variantType);
            var record = TypeSpec.recordBuilder(variant.name())
                    .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                    .addSuperinterface(typeName)
                    .recordConstructor(com.palantir.javapoet.MethodSpec.compactConstructorBuilder()
                            .addParameters(variant.fields())
                            .build());
            new BuilderWriter(context.builderSetterPrefix()).enrichWithBuilder(record, variantType, variant.fields());
            builder.addType(record.build());
        });
        fileOutput.writeFile(manifest.packageName(), name, builder.build());
        return typeName;
    }

    private static String leafName(String name) {
        var dotIndex = name.lastIndexOf('.');
        return dotIndex >= 0 ? name.substring(dotIndex + 1) : name;
    }

    private static String capitalize(String name) {
        return name.isEmpty() ? name : Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    private record Variant(String name, List<ParameterSpec> fields) {}
}
