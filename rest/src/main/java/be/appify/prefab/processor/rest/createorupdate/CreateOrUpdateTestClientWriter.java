package be.appify.prefab.processor.rest.createorupdate;

import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.TestClientArguments;
import be.appify.prefab.processor.rest.PathVariables;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import java.util.List;
import java.util.ArrayList;
import java.util.Locale;
import java.util.stream.Collectors;
import javax.lang.model.element.Modifier;
import org.springframework.http.MediaType;
import org.springframework.http.HttpMethod;
import org.springframework.web.multipart.MultipartFile;

import static be.appify.prefab.processor.TestClasses.MOCK_MVC_REQUEST_BUILDERS;
import static be.appify.prefab.processor.TestClasses.MOCK_MVC_RESULT_MATCHERS;
import static be.appify.prefab.processor.TestClasses.MOCK_PART;
import static be.appify.prefab.processor.TestClasses.TEST_UTIL;
import static org.apache.commons.lang3.StringUtils.uncapitalize;

class CreateOrUpdateTestClientWriter {

    List<MethodSpec> createOrUpdateMethods(AggregateManifest manifest, CreateOrUpdateManifest createOrUpdate,
            PrefabContext context) {
        var endpoint = RestEndpointSettings.resolve(createOrUpdate.createConstructor(), Create.class);
        var path = "/" + ControllerUtil.pathOf(manifest) + endpoint.path();
        var input = CreateOrUpdateInput.of(manifest, createOrUpdate, endpoint.path(), context);
        var prefixParams = new ArrayList<ParameterSpec>();
        input.parent().ifPresent(name -> prefixParams.add(ParameterSpec.builder(
                String.class, ControllerUtil.parentPathVariable(manifest.parent().orElseThrow())).build()));
        input.paths().forEach(name -> prefixParams.add(ParameterSpec.builder(String.class, name).build()));
        var route = new ClientRoute(path, endpoint.method(), prefixParams,
                PathVariables.extractFrom(path).stream().collect(Collectors.joining(", ")),
                createOrUpdate.createConstructor().getAnnotation(Create.class));
        var bodyParams = input.transport().body();

        var bodyType = ClassName.get(
                manifest.packageName() + (input.needsAdapter() ? ".infrastructure.http" : ".application"),
                "Create%s%sRequest".formatted(manifest.simpleName(), input.needsAdapter() ? "Http" : ""));
        var requestVarName = uncapitalize(manifest.simpleName());

        if (bodyParams.isEmpty()) {
            return List.of(buildNoBodyMethod(manifest, route));
        }

        var individualBodyParams = bodyParams.stream()
                .flatMap(p -> context.requestParameterBuilder().buildTestClientParameter(p, Frontend.REST).stream())
                .toList();
        var allIndividualParams = java.util.stream.Stream.concat(
                prefixParams.stream(),
                individualBodyParams.stream()).toList();

        var requestParts = bodyParams.stream()
                .flatMap(p -> context.requestParameterBuilder().buildMethodParameter(p, Frontend.REST).stream())
                .toList();
        return List.of(
                buildIndividualParamsMethod(manifest, route, allIndividualParams, bodyType,
                        individualBodyParams),
                buildRequestOverload(manifest, route, bodyType, requestVarName, requestParts));
    }

    private MethodSpec buildNoBodyMethod(
            AggregateManifest manifest,
            ClientRoute route
    ) {
        return MethodSpec.methodBuilder("create" + manifest.simpleName())
                .addModifiers(Modifier.PUBLIC)
                .returns(String.class)
                .addException(Exception.class)
                .addParameters(route.parameters())
                .addStatement("""
                                var result = mockMvc.perform($T.$N($L)$L)
                                        .andExpect($T.status().isCreated())""",
                        MOCK_MVC_REQUEST_BUILDERS,
                        route.method().toLowerCase(Locale.ROOT),
                        route.pathExpression(),
                        ControllerUtil.withMockUser(route.create().security()),
                        MOCK_MVC_RESULT_MATCHERS)
                .addStatement("return $T.idOf(result)", TEST_UTIL)
                .build();
    }

    private MethodSpec buildIndividualParamsMethod(
            AggregateManifest manifest,
            ClientRoute route,
            List<ParameterSpec> allIndividualParams,
            ClassName bodyType,
            List<ParameterSpec> individualBodyParams
    ) {
        var bodyParamNames = TestClientArguments.of(individualBodyParams);
        var call = route.arguments().isEmpty() ? "new $T($L)" : route.arguments() + ", new $T($L)";
        return MethodSpec.methodBuilder("create" + manifest.simpleName())
                .addModifiers(Modifier.PUBLIC)
                .returns(String.class)
                .addParameters(allIndividualParams)
                .addException(Exception.class)
                .addStatement("return create$L(" + call + ")", manifest.simpleName(), bodyType, bodyParamNames)
                .build();
    }

    private MethodSpec buildRequestOverload(
            AggregateManifest manifest,
            ClientRoute route,
            ClassName bodyType,
            String requestVarName,
            List<ParameterSpec> requestParts
    ) {
        var method = MethodSpec.methodBuilder("create" + manifest.simpleName())
                .addModifiers(Modifier.PUBLIC)
                .returns(String.class)
                .addException(Exception.class)
                .addParameters(route.parameters())
                .addParameter(bodyType, requestVarName);
        if (!requestParts.isEmpty()) {
            requestParts.forEach(part -> {
                if (part.type().equals(ClassName.get(MultipartFile.class))) {
                    method.addStatement("var $NMock = $T.mockMultipartFile($S, $N.$N())",
                            part.name(), TEST_UTIL, part.name(), requestVarName, part.name());
                }
            });
            method.addStatement("var bodyPart = new $T($S, null, jsonMapper.writeValueAsBytes($N), $T.APPLICATION_JSON)",
                    MOCK_PART, "body", requestVarName, MediaType.class);
            var parts = requestParts.stream()
                    .filter(part -> part.type().equals(ClassName.get(MultipartFile.class)))
                    .map(part -> CodeBlock.of(".file($NMock)", part.name()))
                    .collect(CodeBlock.joining(""));
            return method.addStatement("""
                            var result = mockMvc.perform($T.multipart($T.valueOf($S), $L)$L
                                    $L.part(bodyPart))
                                    .andExpect($T.status().isCreated())""",
                            MOCK_MVC_REQUEST_BUILDERS, HttpMethod.class, route.method().toUpperCase(Locale.ROOT),
                            route.pathExpression(), ControllerUtil.withMockUser(route.create().security()), parts,
                            MOCK_MVC_RESULT_MATCHERS)
                    .addStatement("return $T.idOf(result)", TEST_UTIL).build();
        }
        return method
                .addStatement("""
                                var result = mockMvc.perform($T.$N($L)$L
                                .contentType($T.APPLICATION_JSON)
                                .content(jsonMapper.writeValueAsString($L)))
                                .andExpect($T.status().isCreated())""",
                        MOCK_MVC_REQUEST_BUILDERS,
                        route.method().toLowerCase(Locale.ROOT),
                        route.pathExpression(),
                        ControllerUtil.withMockUser(route.create().security()),
                        MediaType.class,
                        requestVarName,
                        MOCK_MVC_RESULT_MATCHERS)
                .addStatement("return $T.idOf(result)", TEST_UTIL)
                .build();
    }

    private record ClientRoute(String path, String method, List<ParameterSpec> parameters,
            String pathArguments, Create create) {
        private String arguments() {
            return parameters.stream().map(ParameterSpec::name).collect(Collectors.joining(", "));
        }

        private CodeBlock pathExpression() {
            return pathArguments.isEmpty() ? CodeBlock.of("$S", path)
                    : CodeBlock.of("$S, $L", path, pathArguments);
        }
    }
}
