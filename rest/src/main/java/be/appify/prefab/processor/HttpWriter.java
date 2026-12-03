package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.Computed;
import be.appify.prefab.core.annotations.Doc;
import be.appify.prefab.core.annotations.Example;
import be.appify.prefab.core.annotations.OutputTarget;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.autocomplete.AutocompletePlugin;
import be.appify.prefab.processor.rest.autocomplete.RestAutocomplete;
import be.appify.prefab.processor.rest.binary.BinaryPlugin;
import be.appify.prefab.processor.rest.binary.RestBinary;
import be.appify.prefab.processor.rest.create.CreatePlugin;
import be.appify.prefab.processor.rest.create.RestCreate;
import be.appify.prefab.processor.rest.createorupdate.CreateOrUpdatePlugin;
import be.appify.prefab.processor.rest.createorupdate.RestCreateOrUpdate;
import be.appify.prefab.processor.rest.delete.DeletePlugin;
import be.appify.prefab.processor.rest.delete.RestDelete;
import be.appify.prefab.processor.rest.getbyid.GetByIdControllerWriter;
import be.appify.prefab.processor.rest.getbyid.GetByIdPlugin;
import be.appify.prefab.processor.rest.getlist.GetListPlugin;
import be.appify.prefab.processor.rest.getlist.RestGetList;
import be.appify.prefab.processor.rest.stream.RestStream;
import be.appify.prefab.processor.rest.stream.StreamPlugin;
import be.appify.prefab.processor.rest.update.RestUpdate;
import be.appify.prefab.processor.rest.update.UpdatePlugin;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import com.palantir.javapoet.TypeSpec;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static be.appify.prefab.processor.CaseUtil.toKebabCase;
import static be.appify.prefab.processor.rest.ControllerUtil.responseType;
import static javax.lang.model.element.Modifier.FINAL;
import static javax.lang.model.element.Modifier.PRIVATE;
import static javax.lang.model.element.Modifier.PUBLIC;
import static javax.lang.model.element.Modifier.STATIC;

class HttpWriter {
    private static final ClassName JSON_TYPE_INFO =
            ClassName.get("com.fasterxml.jackson.annotation", "JsonTypeInfo");
    private static final ClassName JSON_SUB_TYPES =
            ClassName.get("com.fasterxml.jackson.annotation", "JsonSubTypes");
    private static final ClassName JSON_SUB_TYPE =
            ClassName.get("com.fasterxml.jackson.annotation", "JsonSubTypes", "Type");
    private static final ClassName JSON_PROPERTY =
            ClassName.get("com.fasterxml.jackson.annotation", "JsonProperty");

    private final FileOutput fileWriter;
    private final PrefabContext context;

    HttpWriter(PrefabContext context) {
        this.context = context;
        fileWriter = new OutputTargetFileOutput(context, "infrastructure.http", OutputTarget.MAIN);
    }

    void writeHttpLayer(AggregateManifest manifest, List<Operation> exposed) {
        fileWriter.setOriginatingElements(manifest.type().asElement());
        writeController(manifest, exposed);
        writeResponseRecord(manifest);
    }

    void writePolymorphicHttpLayer(PolymorphicAggregateManifest manifest, List<Operation> exposed) {
        fileWriter.setOriginatingElements(manifest.type().asElement());
        writePolymorphicController(manifest, exposed);
        writePolymorphicResponseType(manifest);
    }

    private void writeController(AggregateManifest manifest, List<Operation> exposed) {
        var serviceType = ClassName.get("%s.application".formatted(manifest.packageName()),
                "%sService".formatted(manifest.simpleName()));
        var type = TypeSpec.classBuilder("%sController".formatted(manifest.simpleName()))
                .addModifiers(PUBLIC)
                .addAnnotation(RestController.class)
                .addAnnotation(AnnotationSpec.builder(RequestMapping.class)
                        .addMember("path", "$S", ControllerUtil.pathOf(manifest))
                        .build());
        ControllerUtil.tagAnnotation(manifest.simpleName()).ifPresent(type::addAnnotation);
        type.addField(serviceType, "service", PRIVATE, FINAL)
                .addMethod(MethodSpec.constructorBuilder()
                        .addParameter(serviceType, "service")
                        .addStatement("this.service = service")
                        .build())
                .addMethod(toResponseMethod(manifest));
        new PluginContributions(context)
                .apply(manifest.type().asElement(), type, OutputTarget.TEST, plugin -> {
                    if (plugin instanceof GetByIdPlugin && hasGetById(exposed)) {
                        var annotation = manifest.annotationsOfType(GetById.class).stream().findFirst().orElseThrow();
                        type.addMethod(new GetByIdControllerWriter().getByIdMethod(manifest, annotation));
                    }
                    if (plugin instanceof GetListPlugin && hasGetList(exposed)) {
                        new RestGetList(context).writeController(manifest, type);
                    }
                    if (plugin instanceof AutocompletePlugin) {
                        new RestAutocomplete().writeController(manifest, exposed, type);
                    }
                    if (plugin instanceof StreamPlugin) {
                        new RestStream().writeController(manifest, exposed, type);
                    }
                    if (plugin instanceof BinaryPlugin) {
                        exposed.stream().filter(Operation.Download.class::isInstance)
                                .map(Operation.Download.class::cast)
                                .forEach(operation -> new RestBinary(context).writeController(manifest, operation, type));
                    }
                    if (plugin instanceof CreateOrUpdatePlugin createOrUpdate) {
                        new RestCreateOrUpdate(context, createOrUpdate).writeController(manifest, exposed, type);
                    }
                    if (plugin instanceof CreatePlugin create) {
                        new RestCreate(context, create).writeController(manifest, exposed, type);
                    }
                    if (plugin instanceof UpdatePlugin update) {
                        new RestUpdate(context, update).writeController(manifest, exposed, type);
                    }
                    if (plugin instanceof DeletePlugin) {
                        exposed.stream().filter(Operation.Delete.class::isInstance)
                                .map(Operation.Delete.class::cast).findFirst()
                                .ifPresent(operation -> new RestDelete(context).writeController(manifest, operation, type));
                    }
                    plugin.writeController(manifest, type);
                });
        fileWriter.writeFile(manifest.packageName(), "%sController".formatted(manifest.simpleName()), type.build());
    }

    private void writePolymorphicController(PolymorphicAggregateManifest manifest, List<Operation> exposed) {
        var serviceType = ClassName.get("%s.application".formatted(manifest.packageName()),
                "%sService".formatted(manifest.simpleName()));
        var polymorphicResponseType = ControllerUtil.responseType(manifest);
        var type = TypeSpec.classBuilder("%sController".formatted(manifest.simpleName()))
                .addModifiers(PUBLIC)
                .addAnnotation(RestController.class)
                .addAnnotation(AnnotationSpec.builder(RequestMapping.class)
                        .addMember("path", "$S", ControllerUtil.pathOf(manifest))
                        .build());
        ControllerUtil.tagAnnotation(manifest.simpleName()).ifPresent(type::addAnnotation);
        type.addField(serviceType, "service", PRIVATE, FINAL)
                .addMethod(MethodSpec.constructorBuilder()
                        .addParameter(serviceType, "service")
                        .addStatement("this.service = service")
                        .build())
                .addMethod(polymorphicToResponseMethod(manifest, polymorphicResponseType));

        new PluginContributions(context)
                .apply(manifest.type().asElement(), type, OutputTarget.TEST, plugin -> {
                    if (plugin instanceof GetByIdPlugin && hasGetById(exposed)) {
                        var annotation = manifest.annotationsOfType(GetById.class).stream().findFirst().orElseThrow();
                        type.addMethod(new GetByIdControllerWriter().getByIdMethod(manifest, annotation));
                    }
                    if (plugin instanceof GetListPlugin && hasGetList(exposed)) {
                        new RestGetList(context).writeController(manifest, type);
                    }
                    if (plugin instanceof CreatePlugin create) {
                        new RestCreate(context, create).writeController(manifest, exposed, type);
                    }
                    if (plugin instanceof UpdatePlugin update) {
                        new RestUpdate(context, update).writeController(manifest, exposed, type);
                    }
                    if (plugin instanceof DeletePlugin) {
                        exposed.stream().filter(Operation.Delete.class::isInstance)
                                .map(Operation.Delete.class::cast).findFirst()
                                .ifPresent(operation -> new RestDelete(context).writeController(manifest, operation, type));
                    }
                    plugin.writePolymorphicController(manifest, type);
                });

        fileWriter.writeFile(manifest.packageName(), "%sController".formatted(manifest.simpleName()), type.build());
    }

    private static boolean hasGetById(List<Operation> exposed) {
        return exposed.stream().anyMatch(Operation.GetById.class::isInstance);
    }

    private static boolean hasGetList(List<Operation> exposed) {
        return exposed.stream().anyMatch(Operation.GetList.class::isInstance);
    }

    private MethodSpec polymorphicToResponseMethod(PolymorphicAggregateManifest manifest,
            ClassName polymorphicResponseType) {
        return MethodSpec.methodBuilder("toResponse")
                .addModifiers(PRIVATE, STATIC)
                .returns(ParameterizedTypeName.get(ClassName.get(ResponseEntity.class), polymorphicResponseType))
                .addParameter(ParameterizedTypeName.get(ClassName.get(Optional.class),
                        manifest.type().asTypeName()), "aggregateRoot")
                .addStatement("""
                        return aggregateRoot
                            .map($T::from)
                            .map(ResponseEntity::ok)
                            .orElse(ResponseEntity.notFound().build())""",
                        polymorphicResponseType)
                .build();
    }

    private MethodSpec toResponseMethod(ClassManifest manifest) {
        return MethodSpec.methodBuilder("toResponse")
                .addModifiers(PRIVATE, STATIC)
                .returns(ParameterizedTypeName.get(ClassName.get(ResponseEntity.class),
                        responseType(manifest)))
                .addParameter(ParameterizedTypeName.get(ClassName.get(Optional.class),
                                ClassName.get(manifest.packageName(), manifest.simpleName())),
                        "aggregateRoot")
                .addStatement("""
                                return aggregateRoot
                                    .map($T::from)
                                    .map(ResponseEntity::ok)
                                    .orElse(ResponseEntity.notFound().build())""".stripIndent(),
                        responseType(manifest))
                .build();
    }

    private void writeResponseRecord(ClassManifest manifest) {
        var typeBuilder = TypeSpec.recordBuilder("%sResponse".formatted(manifest.simpleName()))
                .addModifiers(PUBLIC);
        if (ControllerUtil.OPENAPI_INCLUDED) {
            var docAnnotation = manifest.annotationsOfType(Doc.class).stream().findFirst();
            docAnnotation.ifPresent(d -> typeBuilder.addAnnotation(
                    AnnotationSpec.builder(ClassName.get("io.swagger.v3.oas.annotations.media", "Schema"))
                            .addMember("description", "$S", d.value())
                            .build()));
        }
        var recordParams = Stream.concat(manifest.responseFields().stream()
                                .map(field -> {
                                    var paramBuilder = ParameterSpec.builder(
                                            field.type().asTypeName(),
                                            field.name());
                                    if (ControllerUtil.OPENAPI_INCLUDED) {
                                        var exampleAnnotation = field.getAnnotation(Example.class);
                                        var docAnnotation = field.getAnnotation(Doc.class);
                                        if (exampleAnnotation.isPresent() || docAnnotation.isPresent()) {
                                            var schemaClass = ClassName.get("io.swagger.v3.oas.annotations.media", "Schema");
                                            var schemaBuilder = AnnotationSpec.builder(schemaClass);
                                            exampleAnnotation.ifPresent(e -> schemaBuilder.addMember("example", "$S", e.value().value()));
                                            docAnnotation.ifPresent(d -> schemaBuilder.addMember("description", "$S", d.value().value()));
                                            paramBuilder.addAnnotation(schemaBuilder.build());
                                        }
                                    }
                                    return paramBuilder.build();
                                }), computedParameters(manifest).stream()).toList();
        typeBuilder.recordConstructor(MethodSpec.compactConstructorBuilder()
                        .addParameters(recordParams)
                        .build())
                .addMethod(MethodSpec.methodBuilder("from")
                        .addModifiers(PUBLIC, STATIC)
                        .returns(responseType(manifest))
                        .addParameter(ParameterSpec.builder(
                                ClassName.get(manifest.packageName(), manifest.simpleName()),
                                "aggregateRoot"
                        ).build())
                        .addStatement("return new $T($L)",
                                responseType(manifest),
                                responseAccessors(manifest, "aggregateRoot")
                        )
                        .build());
        new BuilderWriter(context.builderSetterPrefix()).enrichWithBuilder(typeBuilder, responseType(manifest), recordParams);
        fileWriter.writeFile(manifest.packageName(), "%sResponse".formatted(manifest.simpleName()), typeBuilder.build());
    }

    private void writePolymorphicResponseType(PolymorphicAggregateManifest manifest) {
        var responseName = "%sResponse".formatted(manifest.simpleName());
        var responseClassName = ControllerUtil.responseType(manifest);
        var outerInterface = TypeSpec.interfaceBuilder(responseName)
                .addModifiers(PUBLIC)
                .addModifiers(javax.lang.model.element.Modifier.SEALED)
                .addAnnotation(buildJsonTypeInfo())
                .addAnnotation(buildJsonSubTypes(manifest, responseName));
        buildPermittedNames(manifest, responseName).forEach(outerInterface::addPermittedSubclass);
        manifest.subtypes().forEach(subtype ->
                outerInterface.addType(buildSubtypeResponseRecord(manifest, subtype, responseName, responseClassName)));
        outerInterface.addMethod(buildPolymorphicFromMethod(manifest, responseClassName, responseName));
        fileWriter.writeFile(manifest.packageName(), responseName, outerInterface.build());
    }

    // The type is an existing property of every subtype response rather than added by the type serializer: Jackson
    // only adds a type id when the declared type is polymorphic, and the elements of a page are declared as Object
    private AnnotationSpec buildJsonTypeInfo() {
        return AnnotationSpec.builder(JSON_TYPE_INFO)
                .addMember("use", "$T.Id.NAME", JSON_TYPE_INFO)
                .addMember("include", "$T.As.EXISTING_PROPERTY", JSON_TYPE_INFO)
                .addMember("property", "$S", "type")
                .build();
    }

    private static MethodSpec buildTypeProperty(String subtypeName) {
        return MethodSpec.methodBuilder("type")
                .addModifiers(PUBLIC)
                .addAnnotation(AnnotationSpec.builder(JSON_PROPERTY).addMember("value", "$S", "type").build())
                .returns(String.class)
                .addStatement("return $S", subtypeName)
                .build();
    }

    private AnnotationSpec buildJsonSubTypes(PolymorphicAggregateManifest manifest, String responseName) {
        var subTypeAnnotations = manifest.subtypes().stream()
                .map(subtype -> {
                    var subtypeName = lastSimpleName(subtype.simpleName());
                    var subtypeResponseClass = ClassName.get(
                            "%s.infrastructure.http".formatted(manifest.packageName()),
                            responseName, "%sResponse".formatted(subtypeName));
                    return AnnotationSpec.builder(JSON_SUB_TYPE)
                            .addMember("value", "$T.class", subtypeResponseClass)
                            .addMember("name", "$S", subtypeName)
                            .build();
                })
                .toList();
        return AnnotationSpec.builder(JSON_SUB_TYPES)
                .addMember("value", "{$L}",
                        subTypeAnnotations.stream()
                                .map(a -> CodeBlock.of("$L", a))
                                .collect(CodeBlock.joining(", ")))
                .build();
    }

    private List<ClassName> buildPermittedNames(PolymorphicAggregateManifest manifest, String responseName) {
        return manifest.subtypes().stream()
                .map(subtype -> ClassName.get(
                        "%s.infrastructure.http".formatted(manifest.packageName()),
                        responseName, "%sResponse".formatted(lastSimpleName(subtype.simpleName()))))
                .toList();
    }

    private TypeSpec buildSubtypeResponseRecord(PolymorphicAggregateManifest manifest, ClassManifest subtype,
            String responseName, ClassName responseClassName) {
        var subtypeName = lastSimpleName(subtype.simpleName());
        var subtypeResponseName = "%sResponse".formatted(subtypeName);
        var subtypeResponseClassName = ClassName.get(
                "%s.infrastructure.http".formatted(manifest.packageName()),
                responseName, subtypeResponseName);
        var fromMethod = MethodSpec.methodBuilder("from")
                .addModifiers(PUBLIC, STATIC)
                .returns(subtypeResponseClassName)
                .addParameter(subtype.type().asTypeName(), "subtype")
                .addStatement("return new $T($L)",
                        subtypeResponseClassName,
                        responseAccessors(subtype, "subtype"))
                .build();
        var recordParams = Stream.concat(subtype.responseFields().stream()
                        .map(field -> ParameterSpec.builder(field.type().asTypeName(), field.name()).build()),
                computedParameters(subtype).stream()).toList();
        var builder = TypeSpec.recordBuilder(subtypeResponseName)
                .addModifiers(PUBLIC, STATIC)
                .addSuperinterface(responseClassName)
                .recordConstructor(MethodSpec.compactConstructorBuilder()
                        .addParameters(recordParams)
                        .build())
                .addMethod(fromMethod)
                .addMethod(buildTypeProperty(subtypeName));
        new BuilderWriter(context.builderSetterPrefix()).enrichWithBuilder(builder, subtypeResponseClassName, recordParams);
        return builder.build();
    }

    private MethodSpec buildPolymorphicFromMethod(PolymorphicAggregateManifest manifest,
            ClassName responseClassName, String responseName) {
        var switchCases = manifest.subtypes().stream()
                .map(subtype -> {
                    var subtypeName = lastSimpleName(subtype.simpleName());
                    var subtypeResponseClass = ClassName.get(
                            "%s.infrastructure.http".formatted(manifest.packageName()),
                            responseName, "%sResponse".formatted(subtypeName));
                    return CodeBlock.of("case $T t -> $T.from(t)", subtype.type().asTypeName(),
                            subtypeResponseClass);
                })
                .collect(CodeBlock.joining(";\n"));
        return MethodSpec.methodBuilder("from")
                .addModifiers(PUBLIC, STATIC)
                .returns(responseClassName)
                .addParameter(manifest.type().asTypeName(), "aggregate")
                .addStatement("return switch (aggregate) {\n$L;\n}", switchCases)
                .build();
    }

    private List<ParameterSpec> computedParameters(ClassManifest manifest) {
        return manifest.methodsWith(Computed.class).stream()
                .map(method -> ParameterSpec.builder(
                        TypeManifest.of(method.getReturnType(), context.processingEnvironment()).asTypeName(),
                        method.getSimpleName().toString())
                        .build())
                .toList();
    }

    private String responseAccessors(ClassManifest manifest, String variableName) {
        return Stream.concat(
                        manifest.responseFields().stream().map(VariableManifest::name),
                        manifest.methodsWith(Computed.class).stream()
                                .map(method -> method.getSimpleName().toString()))
                .map(accessor -> "%s.%s()".formatted(variableName, accessor))
                .collect(Collectors.joining(",\n"));
    }

    static String polymorphicPathOf(PolymorphicAggregateManifest manifest) {
        return toKebabCase(manifest.plural());
    }

    private static String lastSimpleName(String simpleName) {
        int dot = simpleName.lastIndexOf('.');
        return dot < 0 ? simpleName : simpleName.substring(dot + 1);
    }

}
