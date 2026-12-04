package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.OutputTarget;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.spring.PrefabPage;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import be.appify.prefab.processor.rest.getlist.GetListUtil;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import java.util.Locale;
import javax.lang.model.element.Modifier;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import tools.jackson.core.type.TypeReference;

import static be.appify.prefab.processor.TestClasses.MOCK_MVC_REQUEST_BUILDERS;
import static be.appify.prefab.processor.TestClasses.MOCK_MVC_RESULT_MATCHERS;

/** Generates HTTP test clients for read views. */
final class RestViewReaderTestWriter {
    private final PrefabContext context;
    private final FileOutput fileWriter;

    RestViewReaderTestWriter(PrefabContext context) {
        this.context = context;
        this.fileWriter = new OutputTargetFileOutput(context, null, OutputTarget.TEST);
    }

    void write(RestViewReaderWriter.ReadView model) {
        var view = model.view();
        var className = "%sClient".formatted(view.simpleName());
        var type = new TestClientWriter(context).buildClientType(view.packageName(), className);
        if (model.getById() != null) {
            var endpoint = RestEndpointSettings.resolve(model.source(), GetById.class);
            type.addMethod(viewGetByIdMethod(model, endpoint));
        }
        if (model.getList() != null) {
            var endpoint = RestEndpointSettings.resolve(model.source(), GetList.class);
            type.addMethod(viewGetListMethod(model, endpoint));
        }
        fileWriter.setPreferredElement(model.source());
        fileWriter.writeFile(view.packageName(), className, type.build());
    }

    private static MethodSpec viewGetByIdMethod(
            RestViewReaderWriter.ReadView model, RestEndpointSettings.Settings endpoint) {
        var view = model.view();
        return MethodSpec.methodBuilder("get" + view.simpleName())
                .addModifiers(Modifier.PUBLIC)
                .returns(view.type().asTypeName())
                .addParameter(String.class, "id")
                .addException(Exception.class)
                .addStatement("var request = $T.$N($S, id)$L",
                        MOCK_MVC_REQUEST_BUILDERS,
                        endpoint.method().toLowerCase(Locale.ROOT),
                        RestViewReaderWriter.basePath(view) + endpoint.path(),
                        ControllerUtil.withMockUser(model.getById().security()))
                .addStatement("""
                        var json = mockMvc.perform(request.accept($T.APPLICATION_JSON))
                                .andExpect($T.status().isOk())
                                .andReturn()
                                .getResponse()
                                .getContentAsString()""",
                        MediaType.class, MOCK_MVC_RESULT_MATCHERS)
                .addStatement("return jsonMapper.readValue(json, $T.class)", view.type().asTypeName())
                .build();
    }

    private static MethodSpec viewGetListMethod(
            RestViewReaderWriter.ReadView model, RestEndpointSettings.Settings endpoint) {
        var view = model.view();
        var returnType = ParameterizedTypeName.get(ClassName.get(PrefabPage.class), view.type().asTypeName());
        return MethodSpec.methodBuilder("find" + view.plural())
                .addModifiers(Modifier.PUBLIC)
                .returns(returnType)
                .addParameter(Pageable.class, "pageable")
                .addParameters(model.filters().stream()
                        .map(filter -> ParameterSpec.builder(
                                GetListUtil.filterParameterType(filter), filter.parameterName()).build())
                        .toList())
                .addException(Exception.class)
                .addStatement("var request = $T.$N($S)$L",
                        MOCK_MVC_REQUEST_BUILDERS,
                        endpoint.method().toLowerCase(Locale.ROOT),
                        RestViewReaderWriter.basePath(view) + endpoint.path(),
                        ControllerUtil.withMockUser(model.getList().security()))
                .addCode("""
                        if (pageable != null && pageable.isPaged()) {
                            request.queryParam("page", String.valueOf(pageable.getPageNumber()))
                                   .queryParam("size", String.valueOf(pageable.getPageSize()));
                        }
                        if (pageable != null && pageable.getSort().isSorted()) {
                            request.queryParam("sort", $T.toRequestParams(pageable.getSort()));
                        }
                        """, ControllerUtil.class)
                .addCode(model.filters().stream()
                        .map(filter -> CodeBlock.of("""
                                if ($N != null) {
                                    request.queryParam($S, String.valueOf($N));
                                }
                                """, filter.parameterName(), filter.parameterName(), filter.parameterName()))
                        .collect(CodeBlock.joining("\n")))
                .addStatement("""
                        var json = mockMvc.perform(request.accept($T.APPLICATION_JSON))
                                .andExpect($T.status().isOk())
                                .andReturn()
                                .getResponse()
                                .getContentAsString()""",
                        MediaType.class, MOCK_MVC_RESULT_MATCHERS)
                .addStatement("return jsonMapper.readValue(json, new $T() {})",
                        ParameterizedTypeName.get(ClassName.get(TypeReference.class), returnType))
                .build();
    }
}
