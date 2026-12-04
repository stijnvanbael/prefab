package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.OutputTarget;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.PathVariables;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.TypeName;
import org.springframework.http.MediaType;

import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import java.util.List;

import static be.appify.prefab.processor.TestClasses.MOCK_MVC_REQUEST_BUILDERS;
import static be.appify.prefab.processor.TestClasses.MOCK_MVC_RESULT_MATCHERS;

/** Generates HTTP test clients for view commands and create forms. */
final class RestViewCommandTestWriter {
    private final PrefabContext context;
    private final FileOutput fileWriter;

    RestViewCommandTestWriter(PrefabContext context) {
        this.context = context;
        this.fileWriter = new OutputTargetFileOutput(context, null, OutputTarget.TEST);
    }

    void writeCommands(TypeElement source, List<RestViewCommandWriter.CommandOperation> operations) {
        var packageName = ClassName.get(source).packageName();
        var className = source.getSimpleName() + "Client";
        var type = new TestClientWriter(context).buildClientType(packageName, className);
        operations.forEach(operation -> type.addMethod(commandMethod(operation, source)));
        fileWriter.setPreferredElement(source);
        fileWriter.writeFile(packageName, className, type.build());
    }

    void writeForm(TypeElement source, ClassManifest form, Create create, RestEndpointSettings.Settings endpoint) {
        var className = form.simpleName() + "Client";
        var type = new TestClientWriter(context).buildClientType(form.packageName(), className);
        type.addMethod(MethodSpec.methodBuilder("create")
                .addModifiers(Modifier.PUBLIC)
                .returns(void.class)
                .addParameter(form.type().asTypeName(), "form")
                .addException(Exception.class)
                .addStatement("""
                        mockMvc.perform($T.$N($S)$L
                                .contentType($T.APPLICATION_JSON)
                                .content(jsonMapper.writeValueAsString(form)))
                                .andExpect($T.status().isCreated())""",
                        MOCK_MVC_REQUEST_BUILDERS, endpoint.method().toLowerCase(),
                        RestViewCommandWriter.basePath(source) + endpoint.path(),
                        ControllerUtil.withMockUser(create.security()), MediaType.class, MOCK_MVC_RESULT_MATCHERS)
                .build());
        fileWriter.setPreferredElement(source);
        fileWriter.writeFile(form.packageName(), className, type.build());
    }

    private static MethodSpec commandMethod(RestViewCommandWriter.CommandOperation operation, TypeElement source) {
        var method = MethodSpec.methodBuilder(operation.method().getSimpleName().toString())
                .addModifiers(Modifier.PUBLIC)
                .returns(void.class)
                .addException(Exception.class)
                .addParameters(operation.method().getParameters().stream()
                        .map(parameter -> ParameterSpec.builder(TypeName.get(parameter.asType()),
                                parameter.getSimpleName().toString()).build())
                        .toList());
        var request = CodeBlock.builder()
                .add("var request = $T.$N($S", MOCK_MVC_REQUEST_BUILDERS,
                        operation.httpMethod().toLowerCase(), RestViewCommandWriter.basePath(source) + operation.path());
        PathVariables.extractFrom(operation.path()).forEach(name -> request.add(", $N", name));
        request.add(")$L", ControllerUtil.withMockUser(operation.security()));
        method.addCode(request.build());
        operation.bodyParameters().stream().findFirst().ifPresent(body ->
                method.addStatement("request.contentType($T.APPLICATION_JSON).content(jsonMapper.writeValueAsString($N))",
                        MediaType.class, body));
        return method.addStatement("""
                        mockMvc.perform(request.accept($T.APPLICATION_JSON))
                                .andExpect($T.status().isOk())""",
                        MediaType.class, MOCK_MVC_RESULT_MATCHERS).build();
    }
}
