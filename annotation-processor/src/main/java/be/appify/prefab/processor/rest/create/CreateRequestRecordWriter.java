package be.appify.prefab.processor.rest.create;

import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.BuilderWriter;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.FileOutput;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.operation.ServiceKeys;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.TypeSpec;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;

import static be.appify.prefab.processor.RequestRecordWriter.writeRecord;
import static org.apache.commons.text.WordUtils.capitalize;

public class CreateRequestRecordWriter {
    public void writeRequestRecord(
            FileOutput fileWriter,
            AggregateManifest manifest,
            ExecutableElement constructor,
            PrefabContext context
    ) {
        writeRequestRecord(fileWriter, manifest, constructor, context, ServiceKeys.names(constructor));
    }

    /** Writes a create request using the provided shared service key names. */
    public void writeRequestRecord(
            FileOutput fileWriter,
            AggregateManifest manifest,
            ExecutableElement constructor,
            PrefabContext context,
            Set<String> pathVarNames
    ) {
        var name = "Create%sRequest".formatted(manifest.simpleName());
        var parentName = CreateServiceWriter.parentFieldName(manifest);
        buildRequestRecord(fileWriter, manifest, constructor, context, pathVarNames, name, parentName);
    }

    private void buildRequestRecord(
            FileOutput fileWriter,
            AggregateManifest manifest,
            ExecutableElement constructor,
            PrefabContext context,
            Set<String> pathVarNames,
            String name,
            Optional<String> parentName
    ) {
        fileWriter.setOriginatingElements(manifest.type().asElement());
        var bodyParams = constructor.getParameters().stream()
                .map(param -> VariableManifest.of(param, context.processingEnvironment()))
                .filter(param -> parentName.map(parentFieldName -> !parentFieldName.equals(param.name())).orElse(true))
                .filter(param -> !pathVarNames.contains(param.name()))
                .toList();
        if (bodyParams.isEmpty()) {
            return;
        }
        var type = writeRecord(ClassName.get(manifest.packageName() + ".application", name),
                bodyParams,
                context.requestParameterBuilder(),
                context.builderSetterPrefix());
        fileWriter.writeFile(manifest.packageName(), name, type);
    }

    void writeUnionRequestInterface(
            FileOutput fileWriter,
            PolymorphicAggregateManifest polymorphic,
            List<Map.Entry<AggregateManifest, ExecutableElement>> group,
            PrefabContext context
    ) {
        fileWriter.setOriginatingElements(Stream.concat(
                Stream.of(polymorphic.type().asElement()),
                group.stream().map(entry -> entry.getKey().type().asElement()))
                .toArray(TypeElement[]::new));
        var unionName = "Create%sRequest".formatted(polymorphic.simpleName());
        var unionClass = ClassName.get(polymorphic.packageName() + ".application", unionName);

        var permittedSubclasses = group.stream()
                .map(e -> nestedClass(polymorphic, unionName, e.getKey()))
                .toList();

        var jsonTypeInfo = ClassName.get("com.fasterxml.jackson.annotation", "JsonTypeInfo");
        var typeInfoAnnotation = AnnotationSpec.builder(jsonTypeInfo)
                .addMember("use", "$T.Id.NAME", jsonTypeInfo)
                .addMember("property", "$S", "type")
                .build();

        var outerInterface = TypeSpec.interfaceBuilder(unionName)
                .addModifiers(Modifier.PUBLIC)
                .addModifiers(javax.lang.model.element.Modifier.SEALED)
                .addAnnotation(typeInfoAnnotation);

        permittedSubclasses.forEach(outerInterface::addPermittedSubclass);

        group.forEach(e -> outerInterface.addType(buildNestedRecord(unionClass, e, context)));

        fileWriter.writeFile(polymorphic.packageName(), unionName, outerInterface.build());
    }

    private TypeSpec buildNestedRecord(
            ClassName unionClass,
            Map.Entry<AggregateManifest, ExecutableElement> entry,
            PrefabContext context
    ) {
        var leafName = leafName(entry.getKey().simpleName());
        var nestedName = "Create%sRequest".formatted(leafName);
        var parentFieldName = CreateServiceWriter.parentFieldName(entry.getKey());
        var keys = ServiceKeys.names(entry.getValue());
        var params = entry.getValue().getParameters().stream()
                .map(p -> VariableManifest.of(p, context.processingEnvironment()))
                .filter(p -> parentFieldName.map(pfn -> !pfn.equals(p.name())).orElse(true))
                .filter(p -> !keys.contains(p.name()))
                .toList();
        var recordParams = params.stream()
                .flatMap(p -> context.requestParameterBuilder().buildBodyParameter(p)
                        .or(() -> context.requestParameterBuilder().buildSharedMethodParameter(p))
                        .stream())
                .toList();
        var builder = TypeSpec.recordBuilder(nestedName)
                .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                .addSuperinterface(unionClass)
                .recordConstructor(MethodSpec.compactConstructorBuilder()
                        .addParameters(recordParams)
                        .build());
        new BuilderWriter(context.builderSetterPrefix())
                .enrichWithBuilder(builder, unionClass.nestedClass(nestedName), recordParams);
        return builder.build();
    }

    private static ClassName nestedClass(PolymorphicAggregateManifest polymorphic, String unionName, AggregateManifest subtype) {
        return ClassName.get(polymorphic.packageName() + ".application", unionName,
                "Create%sRequest".formatted(leafName(subtype.simpleName())));
    }

    void writeRequestRecordForPolymorphic(
            FileOutput fileWriter,
            PolymorphicAggregateManifest polymorphic,
            AggregateManifest subtype,
            ExecutableElement constructor,
            PrefabContext context
    ) {
        fileWriter.setOriginatingElements(subtype.type().asElement());
        var leafName = leafName(subtype.simpleName());
        var name = "Create%sRequest".formatted(leafName);
        var parentFieldName = CreateServiceWriter.parentFieldName(subtype);
        var pathVariables = ServiceKeys.names(constructor);
        var bodyParams = constructor.getParameters().stream()
                .map(param -> VariableManifest.of(param, context.processingEnvironment()))
                .filter(p -> parentFieldName.map(pfn -> !pfn.equals(p.name())).orElse(true))
                .filter(p -> !pathVariables.contains(p.name()))
                .toList();
        if (bodyParams.isEmpty()) {
            return;
        }
        var type = writeRecord(ClassName.get(subtype.packageName() + ".application", name),
                bodyParams,
                context.requestParameterBuilder(),
                context.builderSetterPrefix());
        fileWriter.writeFile(polymorphic.packageName(), name, type);
    }

    private static String leafName(String simpleName) {
        var dotIndex = simpleName.lastIndexOf('.');
        return dotIndex >= 0 ? simpleName.substring(dotIndex + 1) : simpleName;
    }

    void writeRequestRecordForFactory(
            FileOutput fileWriter,
            AggregateManifest manifest,
            ExecutableElement factoryMethod,
            PrefabContext context
    ) {
        var pathVarNames = ServiceKeys.names(factoryMethod);
        var name = capitalize(factoryMethod.getSimpleName().toString()) + "Request";
        var parentName = manifest.parent()
                .filter(p -> !p.type().parameters().isEmpty())
                .map(VariableManifest::name);
        buildRequestRecord(fileWriter, manifest, factoryMethod, context, pathVarNames, name, parentName);
    }
}
