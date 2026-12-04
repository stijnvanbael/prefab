package be.appify.prefab.processor.rest.createorupdate;

import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.operation.CreateOrUpdateBinding;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.TestClientArguments;
import be.appify.prefab.processor.rest.PathVariables;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import be.appify.prefab.processor.rest.create.CreateServiceWriter;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import java.util.HashSet;
import java.util.List;
import java.util.ArrayList;
import java.util.Locale;
import java.util.stream.Collectors;
import javax.lang.model.element.Modifier;
import org.springframework.http.MediaType;

import static be.appify.prefab.processor.TestClasses.MOCK_MVC_REQUEST_BUILDERS;
import static be.appify.prefab.processor.TestClasses.MOCK_MVC_RESULT_MATCHERS;
import static be.appify.prefab.processor.TestClasses.TEST_UTIL;
import static org.apache.commons.lang3.StringUtils.uncapitalize;

class CreateOrUpdateTestClientWriter {

    List<MethodSpec> createOrUpdateMethods(AggregateManifest manifest, CreateOrUpdateManifest createOrUpdate,
            PrefabContext context) {
        var endpoint = RestEndpointSettings.resolve(createOrUpdate.createConstructor(), Create.class);
        var pathVarNames = new HashSet<>(PathVariables.extractFrom(endpoint.path()));
        var lookupVar = createOrUpdate.lookupVariable();
        pathVarNames.add(lookupVar);
        var path = "/" + ControllerUtil.pathOf(manifest) + endpoint.path();

        var params = createOrUpdate.createConstructor().getParameters().stream()
                .map(p -> VariableManifest.of(p, context.processingEnvironment()))
                .toList();
        var parentName = CreateServiceWriter.parentFieldName(manifest);
        var prefixParams = new ArrayList<ParameterSpec>();
        parentName.ifPresent(name -> prefixParams.add(ParameterSpec.builder(
                String.class, ControllerUtil.parentPathVariable(manifest.parent().orElseThrow())).build()));
        prefixParams.add(ParameterSpec.builder(String.class, lookupVar).build());
        CreateOrUpdateBinding.additionalKeys(createOrUpdate.createConstructor(),
                        createOrUpdate.updateManifest().element(), parentName)
                .forEach(name -> prefixParams.add(ParameterSpec.builder(String.class, name).build()));
        var route = new ClientRoute(path, endpoint.method(), prefixParams,
                PathVariables.extractFrom(path).stream().collect(Collectors.joining(", ")),
                createOrUpdate.createConstructor().getAnnotation(Create.class));
        var bodyParams = params.stream()
                .filter(p -> !pathVarNames.contains(p.name()))
                .filter(p -> parentName.map(name -> !name.equals(p.name())).orElse(true))
                .toList();

        var bodyType = ClassName.get(
                "%s.application".formatted(manifest.packageName()),
                "Create%sRequest".formatted(manifest.simpleName()));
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

        return List.of(
                buildIndividualParamsMethod(manifest, route, allIndividualParams, bodyType,
                        individualBodyParams),
                buildRequestOverload(manifest, route, bodyType, requestVarName));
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
                                var result = mockMvc.perform($T.$N($S, $L)$L)
                                        .andExpect($T.status().isCreated())""",
                        MOCK_MVC_REQUEST_BUILDERS,
                        route.method().toLowerCase(Locale.ROOT),
                        route.path(),
                        route.pathArguments(),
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
        return MethodSpec.methodBuilder("create" + manifest.simpleName())
                .addModifiers(Modifier.PUBLIC)
                .returns(String.class)
                .addParameters(allIndividualParams)
                .addException(Exception.class)
                .addStatement("return create$L($L, new $T($L))", manifest.simpleName(), route.arguments(), bodyType,
                        bodyParamNames)
                .build();
    }

    private MethodSpec buildRequestOverload(
            AggregateManifest manifest,
            ClientRoute route,
            ClassName bodyType,
            String requestVarName
    ) {
        return MethodSpec.methodBuilder("create" + manifest.simpleName())
                .addModifiers(Modifier.PUBLIC)
                .returns(String.class)
                .addException(Exception.class)
                .addParameters(route.parameters())
                .addParameter(bodyType, requestVarName)
                .addStatement("""
                                var result = mockMvc.perform($T.$N($S, $L)$L
                                .contentType($T.APPLICATION_JSON)
                                .content(jsonMapper.writeValueAsString($L)))
                                .andExpect($T.status().isCreated())""",
                        MOCK_MVC_REQUEST_BUILDERS,
                        route.method().toLowerCase(Locale.ROOT),
                        route.path(),
                        route.pathArguments(),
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
    }
}
