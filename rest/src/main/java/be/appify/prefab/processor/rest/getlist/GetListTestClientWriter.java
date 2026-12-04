package be.appify.prefab.processor.rest.getlist;

import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.spring.PrefabPage;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.FilterSpec;
import be.appify.prefab.processor.operation.Operation;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import com.palantir.javapoet.TypeName;
import java.util.List;
import javax.lang.model.element.Modifier;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import tools.jackson.core.type.TypeReference;

import static be.appify.prefab.processor.TestClasses.MOCK_MVC_REQUEST_BUILDERS;
import static be.appify.prefab.processor.TestClasses.MOCK_MVC_RESULT_MATCHERS;
import static be.appify.prefab.processor.rest.getlist.GetListUtil.filterPropertiesOf;

class GetListTestClientWriter {
    MethodSpec getListMethod(AggregateOperations aggregate, Operation.GetList operation) {
        var getList = operation.source().getAnnotation(GetList.class);
        var endpoint = RestEndpointSettings.resolve(operation.source(), GetList.class);
        var responseType = ClassName.get("%s.infrastructure.http".formatted(aggregate.packageName()),
                "%sResponse".formatted(aggregate.simpleName()));
        var pageType = ParameterizedTypeName.get(ClassName.get(PrefabPage.class), responseType);
        var method = MethodSpec.methodBuilder("find" + aggregate.plural())
                .addModifiers(Modifier.PUBLIC)
                .returns(pageType)
                .addParameter(Pageable.class, "pageable");
        operation.filters().forEach(filter ->
                method.addParameter(filter.type(), filter.name()));
        aggregate.parent().ifPresent(parent -> method.addParameter(String.class, parent.field()));
        method.addException(Exception.class);
        aggregate.parent().ifPresentOrElse(
                parent -> method.addStatement("var request = $T.$N($S, $L)$L",
                        MOCK_MVC_REQUEST_BUILDERS,
                        endpoint.method().toLowerCase(),
                        "/" + ControllerUtil.pathOf(aggregate) + endpoint.path(),
                        parent.field(),
                        ControllerUtil.withMockUser(getList.security())),
                () -> method.addStatement("var request = $T.$N($S)$L",
                        MOCK_MVC_REQUEST_BUILDERS,
                        endpoint.method().toLowerCase(),
                        "/" + ControllerUtil.pathOf(aggregate) + endpoint.path(),
                        ControllerUtil.withMockUser(getList.security())));
        addPaging(method);
        addSorting(method);
        operation.filters().forEach(filter -> addFilterParam(filter, method));
        return performRequest(method, pageType);
    }

    MethodSpec getListMethod(ClassManifest manifest) {
        var search = manifest.annotationsOfType(GetList.class).stream().findFirst().orElseThrow();
        var endpoint = RestEndpointSettings.resolve(manifest.element(), GetList.class);
        var filterProperties = filterPropertiesOf(manifest);
        var returnType = returnType(manifest);
        var method = methodSignature(manifest, returnType, filterProperties);
        createRequest(manifest, method, search, endpoint);
        addPaging(method);
        addSorting(method);
        for (var property : filterProperties) {
            addFilterParam(property, method);
        }
        return performRequest(method, returnType);
    }

    MethodSpec getListMethodForPolymorphic(PolymorphicAggregateManifest manifest) {
        var search = manifest.annotationsOfType(GetList.class).stream().findFirst().orElseThrow();
        var endpoint = RestEndpointSettings.resolve(manifest.type().asElement(), GetList.class);
        var returnType = polymorphicReturnType(manifest);
        var method = MethodSpec.methodBuilder("find" + manifest.plural())
                .addModifiers(Modifier.PUBLIC)
                .returns(returnType)
                .addParameter(Pageable.class, "pageable");
        manifest.parent().ifPresent(parent -> method.addParameter(String.class, parent.name()));
        method.addException(Exception.class);
        manifest.parent().ifPresentOrElse(
                parent -> method.addStatement("var request = $T.$N($S, $L)$L",
                        MOCK_MVC_REQUEST_BUILDERS,
                        endpoint.method().toLowerCase(),
                        "/" + ControllerUtil.pathOf(manifest) + endpoint.path(),
                        parent.name(),
                        ControllerUtil.withMockUser(search.security())),
                () -> method.addStatement("var request = $T.$N($S)$L",
                        MOCK_MVC_REQUEST_BUILDERS,
                        endpoint.method().toLowerCase(),
                        "/" + ControllerUtil.pathOf(manifest) + endpoint.path(),
                        ControllerUtil.withMockUser(search.security())));
        addPaging(method);
        addSorting(method);
        return performRequest(method, returnType);
    }

    private static ParameterizedTypeName returnType(ClassManifest manifest) {
        return ParameterizedTypeName.get(ClassName.get(PrefabPage.class),
                ClassName.get(manifest.packageName() + ".infrastructure.http",
                        "%sResponse" .formatted(manifest.simpleName())));
    }

    private static ParameterizedTypeName polymorphicReturnType(PolymorphicAggregateManifest manifest) {
        return ParameterizedTypeName.get(ClassName.get(PrefabPage.class),
                ControllerUtil.responseType(manifest));
    }

    private static MethodSpec.Builder methodSignature(
            ClassManifest manifest,
            ParameterizedTypeName returnType,
            List<GetListUtil.FilterManifest> filterProperties
    ) {
        var method = MethodSpec.methodBuilder("find" + manifest.plural())
                .addModifiers(Modifier.PUBLIC)
                .returns(returnType)
                .addParameter(Pageable.class, "pageable");

        for (var filterProperty : filterProperties) {
            method.addParameter(parameterType(filterProperty), filterProperty.parameterName());
        }
        manifest.parent().ifPresent(parent -> method.addParameter(String.class, parent.name()));
        method.addException(Exception.class);
        return method;
    }

    private static TypeName parameterType(GetListUtil.FilterManifest filter) {
        var type = filter.field().type();
        return filter.isRange()
                ? type.asBoxed().asTypeName()
                : GetListUtil.declaredTypeName(type);
    }

    private static void createRequest(
            ClassManifest manifest,
            MethodSpec.Builder method,
            GetList getList,
            RestEndpointSettings.Settings endpoint
    ) {
        manifest.parent().ifPresentOrElse(
                parent -> method.addStatement("var request = $T.$N($S, $L)$L",
                        MOCK_MVC_REQUEST_BUILDERS,
                        endpoint.method().toLowerCase(),
                        "/" + ControllerUtil.pathOf(manifest) + endpoint.path(),
                        parent.name(),
                        ControllerUtil.withMockUser(getList.security())),
                () -> method.addStatement("var request = $T.$N($S)$L",
                        MOCK_MVC_REQUEST_BUILDERS,
                        endpoint.method().toLowerCase(),
                        "/" + ControllerUtil.pathOf(manifest) + endpoint.path(),
                        ControllerUtil.withMockUser(getList.security())));
    }

    private static void addPaging(MethodSpec.Builder method) {
        method.addCode("""
                if (pageable != null && pageable.isPaged()) {
                    request.queryParam("page", String.valueOf(pageable.getPageNumber()))
                           .queryParam("size", String.valueOf(pageable.getPageSize()));
                }
                """);
    }

    private static void addSorting(MethodSpec.Builder method) {
        method.addCode("""
                        if (pageable != null && pageable.getSort().isSorted()) {
                            request.queryParam("sort", $T.toRequestParams(pageable.getSort()));
                        }
                        """,
                ControllerUtil.class);
    }

    private static void addFilterParam(GetListUtil.FilterManifest filter, MethodSpec.Builder method) {
        var type = filter.field().type().asBoxed().asTypeName();
        addFilterParam(filter.parameterName(), type, method);
    }

    private static void addFilterParam(FilterSpec filter, MethodSpec.Builder method) {
        addFilterParam(filter.name(), filter.type(), method);
    }

    private static void addFilterParam(String name, TypeName type, MethodSpec.Builder method) {
        if (type.equals(ClassName.get(String.class))) {
            method.addCode("""
                    if ($N != null) {
                        request.queryParam($S, $N);
                    }
                    """, name, name, name);
        } else {
            method.addCode("""
                    if ($N != null) {
                        request.queryParam($S, String.valueOf($N));
                    }
                    """, name, name, name);
        }
    }

    private static MethodSpec performRequest(MethodSpec.Builder method, ParameterizedTypeName returnType) {
        return method.addStatement("""
                                var json = mockMvc.perform(request.accept($T.APPLICATION_JSON))
                                        .andExpect($T.status().isOk())
                                        .andReturn()
                                        .getResponse()
                                        .getContentAsString()""",
                        MediaType.class,
                        MOCK_MVC_RESULT_MATCHERS
                )
                .addStatement("return jsonMapper.readValue(json, new $T() {})",
                        ParameterizedTypeName.get(ClassName.get(TypeReference.class), returnType))
                .build();
    }
}
