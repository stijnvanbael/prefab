package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.OutputTarget;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.AggregateShape;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.operation.OperationField;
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
import javax.lang.model.element.TypeElement;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static be.appify.prefab.processor.CaseUtil.toKebabCase;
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

    void writeHttpLayer(AggregateManifest manifest, AggregateOperations aggregate, List<Operation> exposed) {
        fileWriter.setOriginatingElements(manifest.type().asElement());
        writeController(manifest, aggregate, exposed);
        writeResponseRecord(aggregate.shape());
    }

    void writePolymorphicHttpLayer(
            PolymorphicAggregateManifest manifest,
            AggregateOperations aggregate,
            List<Operation> exposed
    ) {
        fileWriter.setOriginatingElements(manifest.type().asElement());
        writePolymorphicController(manifest, aggregate, exposed);
        writePolymorphicResponseType(aggregate.shape());
    }

    private void writeController(AggregateManifest manifest, AggregateOperations aggregate, List<Operation> exposed) {
        var serviceType = ClassName.get("%s.application".formatted(manifest.packageName()),
                "%sService".formatted(manifest.simpleName()));
        var type = TypeSpec.classBuilder("%sController".formatted(manifest.simpleName()))
                .addModifiers(PUBLIC)
                .addAnnotation(RestController.class)
                .addAnnotation(AnnotationSpec.builder(RequestMapping.class)
                        .addMember("path", "$S", ControllerUtil.pathOf(aggregate))
                        .build());
        ControllerUtil.tagAnnotation(manifest.simpleName()).ifPresent(type::addAnnotation);
        type.addField(serviceType, "service", PRIVATE, FINAL)
                .addMethod(MethodSpec.constructorBuilder()
                        .addParameter(serviceType, "service")
                        .addStatement("this.service = service")
                        .build())
                .addMethod(toResponseMethod(aggregate.shape()));
        addOperationControllerMethods(aggregate, exposed, type);
        if (isControllerOperationEnabled((TypeElement) aggregate.source(), AutocompletePlugin.class)) {
            new RestAutocomplete().writeController(aggregate, exposed, type);
        }
        if (isControllerOperationEnabled((TypeElement) aggregate.source(), StreamPlugin.class)) {
            new RestStream().writeController(aggregate, exposed, type);
        }
        if (isControllerOperationEnabled((TypeElement) aggregate.source(), BinaryPlugin.class)) {
            new RestBinary(context).writeController(aggregate, exposed, type);
        }
        new PluginContributions(context)
                .apply(manifest.type().asElement(), type, OutputTarget.TEST, plugin -> {
                    if (plugin instanceof AutocompletePlugin && aggregate == null) {
                        new RestAutocomplete().writeController(manifest, exposed, type);
                    }
                    if (plugin instanceof StreamPlugin && aggregate == null) {
                        new RestStream().writeController(manifest, exposed, type);
                    }
                    if (plugin instanceof BinaryPlugin && aggregate == null) {
                        exposed.stream().filter(Operation.Download.class::isInstance)
                                .map(Operation.Download.class::cast)
                                .forEach(operation -> new RestBinary(context).writeController(manifest, operation, type));
                    }
                    if (aggregate == null && plugin instanceof CreateOrUpdatePlugin createOrUpdate) {
                        new RestCreateOrUpdate(context, createOrUpdate).writeController(manifest, exposed, type);
                    }
                    plugin.writeController(manifest, type);
                });
        if (isControllerOperationEnabled((TypeElement) aggregate.source(), CreatePlugin.class)) {
            var source = (TypeElement) aggregate.source();
            context.guard().runOrAbort("REST create", source,
                    () -> context.withPluginOutputTarget(source, CreatePlugin.class,
                            () -> new RestCreate(context).writeController(manifest, aggregate, exposed, type)));
        }
        if (isControllerOperationEnabled((TypeElement) aggregate.source(), UpdatePlugin.class)) {
            var source = (TypeElement) aggregate.source();
            context.guard().runOrAbort("REST update", source,
                    () -> context.withPluginOutputTarget(source, UpdatePlugin.class,
                            () -> new RestUpdate(context).writeController(manifest, aggregate, exposed, type)));
        }
        if (isControllerOperationEnabled((TypeElement) aggregate.source(), CreateOrUpdatePlugin.class)) {
            var source = (TypeElement) aggregate.source();
            context.guard().runOrAbort("REST create-or-update", source,
                    () -> context.withPluginOutputTarget(source, CreateOrUpdatePlugin.class,
                            () -> new RestCreateOrUpdate(context).writeController(manifest, aggregate, exposed, type)));
        }
        fileWriter.writeFile(manifest.packageName(), "%sController".formatted(manifest.simpleName()), type.build());
    }

    private void writePolymorphicController(
            PolymorphicAggregateManifest manifest,
            AggregateOperations aggregate,
            List<Operation> exposed
    ) {
        var serviceType = ClassName.get("%s.application".formatted(manifest.packageName()),
                "%sService".formatted(manifest.simpleName()));
        var polymorphicResponseType = responseType(aggregate.shape());
        var type = TypeSpec.classBuilder("%sController".formatted(manifest.simpleName()))
                .addModifiers(PUBLIC)
                .addAnnotation(RestController.class)
                .addAnnotation(AnnotationSpec.builder(RequestMapping.class)
                        .addMember("path", "$S", ControllerUtil.pathOf(aggregate))
                        .build());
        ControllerUtil.tagAnnotation(manifest.simpleName()).ifPresent(type::addAnnotation);
        type.addField(serviceType, "service", PRIVATE, FINAL)
                .addMethod(MethodSpec.constructorBuilder()
                        .addParameter(serviceType, "service")
                        .addStatement("this.service = service")
                        .build())
                .addMethod(polymorphicToResponseMethod(aggregate.shape(), polymorphicResponseType));

        addOperationControllerMethods(aggregate, exposed, type);
        if (isControllerOperationEnabled((TypeElement) aggregate.source(), BinaryPlugin.class)) {
            new RestBinary(context).writeController(aggregate, exposed, type);
        }
        new PluginContributions(context)
                .apply(manifest.type().asElement(), type, OutputTarget.TEST, plugin -> {
                    if (aggregate == null && plugin instanceof CreatePlugin create) {
                        new RestCreate(context, create).writeController(manifest, exposed, type);
                    }
                    if (aggregate == null && plugin instanceof UpdatePlugin update) {
                        new RestUpdate(context, update).writeController(manifest, exposed, type);
                    }
                    plugin.writePolymorphicController(manifest, type);
                });
        if (aggregate != null && isControllerOperationEnabled((TypeElement) aggregate.source(), CreatePlugin.class)) {
            var source = (TypeElement) aggregate.source();
            context.guard().runOrAbort("REST polymorphic create", source,
                    () -> context.withPluginOutputTarget(source, CreatePlugin.class,
                            () -> new RestCreate(context).writeController(manifest, aggregate, exposed, type)));
        }
        if (aggregate != null && isControllerOperationEnabled((TypeElement) aggregate.source(), UpdatePlugin.class)) {
            var source = (TypeElement) aggregate.source();
            context.guard().runOrAbort("REST polymorphic update", source,
                    () -> context.withPluginOutputTarget(source, UpdatePlugin.class,
                            () -> new RestUpdate(context).writeController(manifest, aggregate, exposed, type)));
        }

        fileWriter.writeFile(manifest.packageName(), "%sController".formatted(manifest.simpleName()), type.build());
    }

    private void addOperationControllerMethods(
            AggregateOperations aggregate,
            List<Operation> exposed,
            TypeSpec.Builder type
    ) {
        var source = (TypeElement) aggregate.source();
        if (isControllerOperationEnabled(source, GetByIdPlugin.class)) {
            exposed.stream()
                    .filter(Operation.GetById.class::isInstance)
                    .map(Operation.GetById.class::cast)
                    .findFirst()
                    .ifPresent(operation -> type.addMethod(
                            new GetByIdControllerWriter().getByIdMethod(aggregate, operation)));
        }
        if (isControllerOperationEnabled(source, GetListPlugin.class)) {
            exposed.stream()
                    .filter(Operation.GetList.class::isInstance)
                    .map(Operation.GetList.class::cast)
                    .findFirst()
                    .ifPresent(operation -> new RestGetList(context).writeController(aggregate, operation, type));
        }
        if (isControllerOperationEnabled(source, DeletePlugin.class)) {
            exposed.stream()
                    .filter(Operation.Delete.class::isInstance)
                    .map(Operation.Delete.class::cast)
                    .findFirst()
                    .ifPresent(operation -> {
                        var delete = new RestDelete(context);
                        if (aggregate.isPolymorphic()) {
                            delete.writePolymorphicController(aggregate, operation, type);
                        } else {
                            delete.writeController(aggregate, operation, type);
                        }
                    });
        }
    }

    private boolean isControllerOperationEnabled(
            TypeElement aggregate,
            Class<?> plugin
    ) {
        return context.isPluginEnabledFor(aggregate, plugin)
                && context.getOutputTargetFor(aggregate, plugin) != OutputTarget.TEST;
    }

    private MethodSpec polymorphicToResponseMethod(AggregateShape shape,
            ClassName polymorphicResponseType) {
        return MethodSpec.methodBuilder("toResponse")
                .addModifiers(PRIVATE, STATIC)
                .returns(ParameterizedTypeName.get(ClassName.get(ResponseEntity.class), polymorphicResponseType))
                .addParameter(ParameterizedTypeName.get(ClassName.get(Optional.class),
                        shape.type()), "aggregateRoot")
                .addStatement("""
                        return aggregateRoot
                            .map($T::from)
                            .map(ResponseEntity::ok)
                            .orElse(ResponseEntity.notFound().build())""",
                        polymorphicResponseType)
                .build();
    }

    private MethodSpec toResponseMethod(AggregateShape shape) {
        return MethodSpec.methodBuilder("toResponse")
                .addModifiers(PRIVATE, STATIC)
                .returns(ParameterizedTypeName.get(ClassName.get(ResponseEntity.class),
                        responseType(shape)))
                .addParameter(ParameterizedTypeName.get(ClassName.get(Optional.class),
                                shape.type()),
                        "aggregateRoot")
                .addStatement("""
                                return aggregateRoot
                                    .map($T::from)
                                    .map(ResponseEntity::ok)
                                    .orElse(ResponseEntity.notFound().build())""".stripIndent(),
                        responseType(shape))
                .build();
    }

    private void writeResponseRecord(AggregateShape shape) {
        var typeBuilder = TypeSpec.recordBuilder("%sResponse".formatted(shape.type().simpleName()))
                .addModifiers(PUBLIC);
        if (ControllerUtil.OPENAPI_INCLUDED && shape.doc().isPresent()) {
            typeBuilder.addAnnotation(
                    AnnotationSpec.builder(ClassName.get("io.swagger.v3.oas.annotations.media", "Schema"))
                            .addMember("description", "$S", shape.doc().orElseThrow())
                            .build());
        }
        var recordParams = shape.responseFields().stream().map(this::responseParameter).toList();
        typeBuilder.recordConstructor(MethodSpec.compactConstructorBuilder()
                        .addParameters(recordParams)
                        .build())
                .addMethod(MethodSpec.methodBuilder("from")
                        .addModifiers(PUBLIC, STATIC)
                        .returns(responseType(shape))
                        .addParameter(shape.type(), "aggregateRoot")
                        .addStatement("return new $T($L)",
                                responseType(shape),
                                responseAccessors(shape, "aggregateRoot")
                        )
                        .build());
        new BuilderWriter(context.builderSetterPrefix()).enrichWithBuilder(typeBuilder, responseType(shape), recordParams);
        fileWriter.writeFile(
                shape.type().packageName(), "%sResponse".formatted(shape.type().simpleName()), typeBuilder.build());
    }

    private ParameterSpec responseParameter(OperationField field) {
        var parameter = ParameterSpec.builder(field.type(), field.name());
        if (ControllerUtil.OPENAPI_INCLUDED && (field.example().isPresent() || field.doc().isPresent())) {
            var schema = AnnotationSpec.builder(ClassName.get("io.swagger.v3.oas.annotations.media", "Schema"));
            field.example().ifPresent(value -> schema.addMember("example", "$S", value));
            field.doc().ifPresent(value -> schema.addMember("description", "$S", value));
            parameter.addAnnotation(schema.build());
        }
        return parameter.build();
    }

    private static ClassName responseType(AggregateShape shape) {
        return ClassName.get(
                "%s.infrastructure.http".formatted(shape.type().packageName()),
                "%sResponse".formatted(shape.type().simpleName()));
    }

    private void writePolymorphicResponseType(AggregateShape shape) {
        var responseName = "%sResponse".formatted(shape.type().simpleName());
        var responseClassName = responseType(shape);
        var outerInterface = TypeSpec.interfaceBuilder(responseName)
                .addModifiers(PUBLIC)
                .addModifiers(javax.lang.model.element.Modifier.SEALED)
                .addAnnotation(buildJsonTypeInfo())
                .addAnnotation(buildJsonSubTypes(shape, responseName));
        buildPermittedNames(shape, responseName).forEach(outerInterface::addPermittedSubclass);
        shape.subtypes().forEach(subtype ->
                outerInterface.addType(buildSubtypeResponseRecord(shape, subtype, responseName, responseClassName)));
        outerInterface.addMethod(buildPolymorphicFromMethod(shape, responseClassName, responseName));
        fileWriter.writeFile(shape.type().packageName(), responseName, outerInterface.build());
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

    private AnnotationSpec buildJsonSubTypes(AggregateShape shape, String responseName) {
        var subTypeAnnotations = shape.subtypes().stream()
                .map(subtype -> {
                    var subtypeName = lastSimpleName(subtype.type().simpleName());
                    var subtypeResponseClass = ClassName.get(
                            "%s.infrastructure.http".formatted(shape.type().packageName()),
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

    private List<ClassName> buildPermittedNames(AggregateShape shape, String responseName) {
        return shape.subtypes().stream()
                .map(subtype -> ClassName.get(
                        "%s.infrastructure.http".formatted(shape.type().packageName()),
                        responseName, "%sResponse".formatted(lastSimpleName(subtype.type().simpleName()))))
                .toList();
    }

    private TypeSpec buildSubtypeResponseRecord(AggregateShape root, AggregateShape subtype,
            String responseName, ClassName responseClassName) {
        var subtypeName = lastSimpleName(subtype.type().simpleName());
        var subtypeResponseName = "%sResponse".formatted(subtypeName);
        var subtypeResponseClassName = ClassName.get(
                "%s.infrastructure.http".formatted(root.type().packageName()),
                responseName, subtypeResponseName);
        var fromMethod = MethodSpec.methodBuilder("from")
                .addModifiers(PUBLIC, STATIC)
                .returns(subtypeResponseClassName)
                .addParameter(subtype.type(), "subtype")
                .addStatement("return new $T($L)",
                        subtypeResponseClassName,
                        responseAccessors(subtype, "subtype"))
                .build();
        var recordParams = subtype.responseFields().stream()
                .map(field -> ParameterSpec.builder(field.type(), field.name()).build())
                .toList();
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

    private MethodSpec buildPolymorphicFromMethod(AggregateShape shape,
            ClassName responseClassName, String responseName) {
        var switchCases = shape.subtypes().stream()
                .map(subtype -> {
                    var subtypeName = lastSimpleName(subtype.type().simpleName());
                    var subtypeResponseClass = ClassName.get(
                            "%s.infrastructure.http".formatted(shape.type().packageName()),
                            responseName, "%sResponse".formatted(subtypeName));
                    return CodeBlock.of("case $T t -> $T.from(t)", subtype.type(),
                            subtypeResponseClass);
                })
                .collect(CodeBlock.joining(";\n"));
        return MethodSpec.methodBuilder("from")
                .addModifiers(PUBLIC, STATIC)
                .returns(responseClassName)
                .addParameter(shape.type(), "aggregate")
                .addStatement("return switch (aggregate) {\n$L;\n}", switchCases)
                .build();
    }

    private String responseAccessors(AggregateShape shape, String variableName) {
        return shape.responseFields().stream()
                .map(field -> "%s.%s()".formatted(variableName, field.name()))
                .collect(java.util.stream.Collectors.joining(",\n"));
    }

    static String polymorphicPathOf(PolymorphicAggregateManifest manifest) {
        return toKebabCase(manifest.plural());
    }

    private static String lastSimpleName(String simpleName) {
        int dot = simpleName.lastIndexOf('.');
        return dot < 0 ? simpleName : simpleName.substring(dot + 1);
    }

}
