package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.OutputTarget;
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
import be.appify.prefab.processor.rest.getbyid.GetByIdPlugin;
import be.appify.prefab.processor.rest.getbyid.GetByIdTestClientWriter;
import be.appify.prefab.processor.rest.getlist.GetListPlugin;
import be.appify.prefab.processor.rest.getlist.RestGetList;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.rest.update.RestUpdate;
import be.appify.prefab.processor.rest.update.UpdatePlugin;
import com.palantir.javapoet.ArrayTypeName;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.FieldSpec;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import com.palantir.javapoet.TypeSpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import java.util.List;

import static be.appify.prefab.processor.TestClasses.ANNOTATION_AWARE_ORDER_COMPARATOR;
import static be.appify.prefab.processor.TestClasses.MOCK_MVC;
import static be.appify.prefab.processor.TestClasses.MOCK_MVC_BUILDERS;
import static be.appify.prefab.processor.TestClasses.MOCK_MVC_CONFIGURER;
import static be.appify.prefab.processor.TestClasses.REQUEST_POST_PROCESSOR;

/** Generates HTTP test clients for REST aggregates. */
public class TestClientWriter {
    private final FileOutput fileWriter;
    private final PrefabContext context;

    /** Creates a writer that writes test support through the processing environment. */
    public TestClientWriter(PrefabContext context) {
        this(context, new OutputTargetFileOutput(context, null, OutputTarget.TEST));
    }

    /** Creates a writer with a custom output target. */
    public TestClientWriter(PrefabContext context, FileOutput fileWriter) {
        this.context = context;
        this.fileWriter = fileWriter;
    }

    /** Generates test support for an aggregate. */
    public void writeTestSupport(AggregateManifest manifest, List<Operation> exposed) {
        writeTestClient(manifest, exposed);
    }

    /** Generates test support from the frontend-neutral aggregate and operation descriptors. */
    public void writeTestSupport(AggregateOperations aggregate, List<Operation> exposed) {
        var source = (TypeElement) aggregate.source();
        var manifest = AggregateManifest.from(source, context.processingEnvironment());
        writeTestClient(manifest, exposed, aggregate);
    }

    /** Generates test support for a polymorphic aggregate. */
    public void writePolymorphicTestSupport(PolymorphicAggregateManifest manifest, List<Operation> exposed) {
        writePolymorphicTestClient(manifest, exposed);
    }

    /** Generates polymorphic test support from the frontend-neutral aggregate and operation descriptors. */
    public void writePolymorphicTestSupport(AggregateOperations aggregate, List<Operation> exposed) {
        var source = (TypeElement) aggregate.source();
        var manifest = PolymorphicAggregateManifest.of(source, context.processingEnvironment());
        writePolymorphicTestClient(manifest, exposed, aggregate);
    }

    private void writeTestClient(AggregateManifest manifest, List<Operation> exposed) {
        writeTestClient(manifest, exposed, null);
    }

    private void writeTestClient(
            AggregateManifest manifest,
            List<Operation> exposed,
            AggregateOperations aggregate
    ) {
        var className = "%sClient".formatted(manifest.simpleName());
        var type = buildClientType(manifest.packageName(), className);
        new PluginContributions(context)
                .apply(manifest.type().asElement(), type, OutputTarget.MAIN, plugin -> {
                    if (aggregate == null && plugin instanceof GetByIdPlugin && hasGetById(exposed)) {
                        type.addMethod(new GetByIdTestClientWriter().getByIdMethod(manifest));
                    }
                    if (aggregate == null && plugin instanceof GetListPlugin && hasGetList(exposed)) {
                        new RestGetList(context).writeClient(manifest, type);
                    }
                    if (aggregate == null && plugin instanceof AutocompletePlugin) {
                        new RestAutocomplete().writeClient(manifest, exposed, type);
                    }
                    if (aggregate == null && plugin instanceof BinaryPlugin) {
                        exposed.stream().filter(Operation.Download.class::isInstance)
                                .map(Operation.Download.class::cast)
                                .forEach(operation -> new RestBinary(context).writeClient(manifest, operation, type));
                    }
                    if (aggregate == null && plugin instanceof CreateOrUpdatePlugin createOrUpdate) {
                        new RestCreateOrUpdate(context, createOrUpdate).writeClient(manifest, exposed, type);
                    }
                    if (aggregate == null && plugin instanceof CreatePlugin create) {
                        new RestCreate(context, create).writeClient(manifest, exposed, type);
                    }
                    if (aggregate == null && plugin instanceof UpdatePlugin update) {
                        new RestUpdate(context, update).writeClient(manifest, exposed, type);
                    }
                    if (aggregate == null && plugin instanceof DeletePlugin && hasDelete(exposed)) {
                        new RestDelete(context).writeClient(manifest, type);
                    }
                    plugin.writeTestClient(manifest, type);
                });
        if (aggregate != null) {
            var source = (TypeElement) aggregate.source();
            var createClientEnabled = context.isPluginEnabledFor(source, CreatePlugin.class)
                    && context.getOutputTargetFor(source, CreatePlugin.class) != OutputTarget.MAIN;
            if (createClientEnabled) {
                context.guard().runOrAbort("REST create test client", source,
                        () -> context.withPluginOutputTarget(source, CreatePlugin.class,
                                () -> new RestCreate(context).writeClient(manifest, aggregate, exposed, type)));
            }
            var updateClientEnabled = context.isPluginEnabledFor(source, UpdatePlugin.class)
                    && context.getOutputTargetFor(source, UpdatePlugin.class) != OutputTarget.MAIN;
            if (updateClientEnabled) {
                context.guard().runOrAbort("REST update test client", source,
                        () -> context.withPluginOutputTarget(source, UpdatePlugin.class,
                                () -> new RestUpdate(context).writeClient(manifest, aggregate, exposed, type)));
            }
            var createOrUpdateClientEnabled = context.isPluginEnabledFor(source, CreateOrUpdatePlugin.class)
                    && context.getOutputTargetFor(source, CreateOrUpdatePlugin.class) != OutputTarget.MAIN;
            if (createOrUpdateClientEnabled) {
                context.guard().runOrAbort("REST create-or-update test client", source,
                        () -> context.withPluginOutputTarget(source, CreateOrUpdatePlugin.class,
                                () -> new RestCreateOrUpdate(context)
                                        .writeClient(manifest, aggregate, exposed, type)));
            }
            addModelReadMethods(aggregate, exposed, type);
            addModelBinaryMethods(aggregate, exposed, type);
            addModelAutocompleteMethods(aggregate, exposed, type);
        }
        fileWriter.setPreferredElement(manifest.type().asElement());
        fileWriter.writeFile(manifest.packageName(), className, type.build());
    }

    private void writePolymorphicTestClient(PolymorphicAggregateManifest manifest, List<Operation> exposed) {
        writePolymorphicTestClient(manifest, exposed, null);
    }

    private void writePolymorphicTestClient(
            PolymorphicAggregateManifest manifest,
            List<Operation> exposed,
            AggregateOperations aggregate
    ) {
        var className = "%sClient".formatted(manifest.simpleName());
        var type = buildClientType(manifest.packageName(), className);
        new PluginContributions(context)
                .apply(manifest.type().asElement(), type, OutputTarget.MAIN, plugin -> {
                    if (aggregate == null && plugin instanceof GetByIdPlugin && hasGetById(exposed)) {
                        type.addMethod(new GetByIdTestClientWriter().getByIdMethodForPolymorphic(manifest));
                    }
                    if (aggregate == null && plugin instanceof GetListPlugin && hasGetList(exposed)) {
                        new RestGetList(context).writeClient(manifest, type);
                    }
                    if (aggregate == null && plugin instanceof CreatePlugin create) {
                        new RestCreate(context, create).writeClient(manifest, exposed, type);
                    }
                    if (aggregate == null && plugin instanceof UpdatePlugin update) {
                        new RestUpdate(context, update).writeClient(manifest, exposed, type);
                    }
                    if (aggregate == null && plugin instanceof DeletePlugin && hasDelete(exposed)) {
                        new RestDelete(context).writeClient(manifest, type);
                    }
                    plugin.writePolymorphicTestClient(manifest, type);
                });
        if (aggregate != null) {
            var source = (TypeElement) aggregate.source();
            var createClientEnabled = context.isPluginEnabledFor(source, CreatePlugin.class)
                    && context.getOutputTargetFor(source, CreatePlugin.class) != OutputTarget.MAIN;
            if (createClientEnabled) {
                context.guard().runOrAbort("REST polymorphic create test client", source,
                        () -> context.withPluginOutputTarget(source, CreatePlugin.class,
                                () -> new RestCreate(context).writeClient(manifest, aggregate, exposed, type)));
            }
            var updateClientEnabled = context.isPluginEnabledFor(source, UpdatePlugin.class)
                    && context.getOutputTargetFor(source, UpdatePlugin.class) != OutputTarget.MAIN;
            if (updateClientEnabled) {
                context.guard().runOrAbort("REST polymorphic update test client", source,
                        () -> context.withPluginOutputTarget(source, UpdatePlugin.class,
                                () -> new RestUpdate(context).writeClient(manifest, aggregate, exposed, type)));
            }
            addModelReadMethods(aggregate, exposed, type);
            addModelBinaryMethods(aggregate, exposed, type);
        }
        fileWriter.setPreferredElement(manifest.type().asElement());
        fileWriter.writeFile(manifest.packageName(), className, type.build());
    }

    private void addModelReadMethods(
            AggregateOperations aggregate,
            List<Operation> exposed,
            TypeSpec.Builder type
    ) {
        var source = (TypeElement) aggregate.source();
        var getByIdPluginEnabled = context.isPluginEnabledFor(source, GetByIdPlugin.class)
                && context.getOutputTargetFor(source, GetByIdPlugin.class) != OutputTarget.MAIN;
        if (getByIdPluginEnabled) {
            exposed.stream()
                    .filter(Operation.GetById.class::isInstance)
                    .map(Operation.GetById.class::cast)
                    .findFirst()
                    .ifPresent(operation ->
                            type.addMethod(new GetByIdTestClientWriter().getByIdMethod(aggregate, operation)));
        }

        var getListPluginEnabled = context.isPluginEnabledFor(source, GetListPlugin.class)
                && context.getOutputTargetFor(source, GetListPlugin.class) != OutputTarget.MAIN;
        if (getListPluginEnabled) {
            exposed.stream()
                    .filter(Operation.GetList.class::isInstance)
                    .map(Operation.GetList.class::cast)
                    .findFirst()
                    .ifPresent(operation -> new RestGetList(context).writeClient(aggregate, operation, type));
        }

        var deletePluginEnabled = context.isPluginEnabledFor(source, DeletePlugin.class)
                && context.getOutputTargetFor(source, DeletePlugin.class) != OutputTarget.MAIN;
        if (deletePluginEnabled) {
            exposed.stream()
                    .filter(Operation.Delete.class::isInstance)
                    .map(Operation.Delete.class::cast)
                    .findFirst()
                    .ifPresent(operation -> {
                        var delete = new RestDelete(context);
                        if (aggregate.isPolymorphic()) {
                            delete.writePolymorphicClient(aggregate, operation, type);
                        } else {
                            delete.writeClient(aggregate, operation, type);
                        }
                    });
        }
    }

    private void addModelBinaryMethods(
            AggregateOperations aggregate,
            List<Operation> exposed,
            TypeSpec.Builder type
    ) {
        var source = (TypeElement) aggregate.source();
        var binaryPluginEnabled = context.isPluginEnabledFor(source, BinaryPlugin.class)
                && context.getOutputTargetFor(source, BinaryPlugin.class) != OutputTarget.MAIN;
        if (binaryPluginEnabled) {
            new RestBinary(context).writeClient(aggregate, exposed, type);
        }
    }

    private void addModelAutocompleteMethods(
            AggregateOperations aggregate,
            List<Operation> exposed,
            TypeSpec.Builder type
    ) {
        var source = (TypeElement) aggregate.source();
        var autocompletePluginEnabled = context.isPluginEnabledFor(source, AutocompletePlugin.class)
                && context.getOutputTargetFor(source, AutocompletePlugin.class) != OutputTarget.MAIN;
        if (autocompletePluginEnabled) {
            new RestAutocomplete().writeClient(aggregate, exposed, type);
        }
    }

    private static boolean hasGetById(List<Operation> exposed) {
        return exposed.stream().anyMatch(Operation.GetById.class::isInstance);
    }

    private static boolean hasGetList(List<Operation> exposed) {
        return exposed.stream().anyMatch(Operation.GetList.class::isInstance);
    }

    private static boolean hasDelete(List<Operation> exposed) {
        return exposed.stream().anyMatch(Operation.Delete.class::isInstance);
    }

    TypeSpec.Builder buildClientType(String packageName, String className) {
        var type = TypeSpec.classBuilder(className)
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(Component.class)
                .addField(FieldSpec.builder(MOCK_MVC, "mockMvc")
                        .addModifiers(Modifier.PRIVATE, Modifier.FINAL)
                        .build())
                .addField(FieldSpec.builder(JsonMapper.class, "jsonMapper")
                        .addModifiers(Modifier.PRIVATE, Modifier.FINAL)
                        .build());
        if (ControllerUtil.SECURITY_INCLUDED) {
            var selfType = ClassName.get(packageName, className);
            type.addField(FieldSpec.builder(securityOverridesType(), "securityOverrides")
                            .addModifiers(Modifier.PRIVATE, Modifier.FINAL)
                            .build())
                    .addMethod(buildConstructor())
                    .addMethod(buildSecurityOverrideConstructor())
                    .addMethod(buildAsMethod(selfType))
                    .addMethod(buildApplySecurityOverrideMethod());
        } else {
            type.addMethod(buildConstructor());
        }
        return type;
    }

    static MethodSpec buildConstructor() {
        var configurersType = ParameterizedTypeName.get(ClassName.get(List.class), MOCK_MVC_CONFIGURER);
        var constructor = MethodSpec.constructorBuilder()
                .addModifiers(Modifier.PUBLIC)
                .addParameter(WebApplicationContext.class, "context")
                .addParameter(JsonMapper.class, "jsonMapper")
                .addParameter(configurersType, "configurers")
                .addStatement("var builder = $T.webAppContextSetup(context)", MOCK_MVC_BUILDERS)
                .addStatement("$T.sort(configurers)", ANNOTATION_AWARE_ORDER_COMPARATOR)
                .addStatement("configurers.forEach(builder::apply)")
                .addStatement("this.mockMvc = builder.build()")
                .addStatement("this.jsonMapper = jsonMapper");
        if (ControllerUtil.SECURITY_INCLUDED) {
            // A second (private) constructor is present to support as(...), so Spring's implicit
            // single-constructor autowiring no longer applies; mark this one explicitly.
            constructor.addAnnotation(Autowired.class);
            constructor.addStatement("this.securityOverrides = $T.of()", ClassName.get(List.class));
        }
        return constructor.build();
    }

    private static MethodSpec buildSecurityOverrideConstructor() {
        return MethodSpec.constructorBuilder()
                .addModifiers(Modifier.PRIVATE)
                .addParameter(MOCK_MVC, "mockMvc")
                .addParameter(JsonMapper.class, "jsonMapper")
                .addParameter(securityOverridesType(), "securityOverrides")
                .addStatement("this.mockMvc = mockMvc")
                .addStatement("this.jsonMapper = jsonMapper")
                .addStatement("this.securityOverrides = securityOverrides")
                .build();
    }

    private static MethodSpec buildAsMethod(ClassName selfType) {
        return MethodSpec.methodBuilder("as")
                .addModifiers(Modifier.PUBLIC)
                .varargs()
                .returns(selfType)
                .addParameter(ArrayTypeName.of(REQUEST_POST_PROCESSOR), "requestPostProcessors")
                .addStatement("return new $T(mockMvc, jsonMapper, $T.of(requestPostProcessors))", selfType, ClassName.get(List.class))
                .build();
    }

    private static MethodSpec buildApplySecurityOverrideMethod() {
        return MethodSpec.methodBuilder("applySecurityOverride")
                .addModifiers(Modifier.PRIVATE)
                .returns(REQUEST_POST_PROCESSOR)
                .addParameter(REQUEST_POST_PROCESSOR, "defaultPostProcessor")
                .beginControlFlow("if (securityOverrides.isEmpty())")
                .addStatement("return defaultPostProcessor")
                .endControlFlow()
                .addStatement("""
                        return request -> {
                            for ($T override : securityOverrides) {
                                request = override.postProcessRequest(request);
                            }
                            return request;
                        }""", REQUEST_POST_PROCESSOR)
                .build();
    }

    private static ParameterizedTypeName securityOverridesType() {
        return ParameterizedTypeName.get(ClassName.get(List.class), REQUEST_POST_PROCESSOR);
    }

}
