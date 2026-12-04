package be.appify.prefab.processor.rest.create;

import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.operation.ServiceKeys;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.PathVariables;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import be.appify.prefab.processor.rest.RestOperationInput;
import be.appify.prefab.processor.rest.TestClientArguments;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import org.springframework.http.MediaType;
import org.springframework.http.HttpMethod;
import org.springframework.web.multipart.MultipartFile;

import static be.appify.prefab.processor.TestClasses.MOCK_MVC_REQUEST_BUILDERS;
import static be.appify.prefab.processor.TestClasses.MOCK_MVC_RESULT_MATCHERS;
import static be.appify.prefab.processor.TestClasses.MOCK_PART;
import static be.appify.prefab.processor.TestClasses.TEST_UTIL;
import static org.apache.commons.lang3.StringUtils.capitalize;
import static org.apache.commons.lang3.StringUtils.uncapitalize;

class CreateTestClientWriter {

    List<MethodSpec> asyncCreateMethods(AggregateManifest manifest, ExecutableElement factoryMethod, PrefabContext context) {
        var create = Objects.requireNonNull(factoryMethod.getAnnotation(Create.class));
        var endpoint = RestEndpointSettings.resolve(factoryMethod, Create.class);
        var pathVarNames = PathVariables.extractFrom(endpoint.path());
        var methodName = factoryMethod.getSimpleName().toString();
        var createMethodInfo = getCreateMethodInfo(manifest, factoryMethod, context, pathVarNames);
        var pathVarNamesStr = createMethodInfo.pathVarParams().stream().map(ParameterSpec::name).collect(Collectors.joining(", "));
        if (createMethodInfo.bodyParams().isEmpty()) {
            return List.of(buildAsyncNoBodyMethod(manifest, create, endpoint, methodName,
                    createMethodInfo.parentPathParam(), createMethodInfo.pathVarParams(), pathVarNamesStr));
        }
        var individualBodyParams = createMethodInfo.bodyParams().stream()
                .flatMap(param -> context.requestParameterBuilder().buildTestClientParameter(param, Frontend.REST).stream())
                .toList();
        var allIndividualParams = Stream.concat(
                        Stream.concat(createMethodInfo.parentPathParam().stream(), createMethodInfo.pathVarParams().stream()),
                        individualBodyParams.stream())
                .toList();
        var bodyType = bodyType(manifest, factoryMethod, context, pathVarNames, capitalize(methodName));
        var requestParts = createMethodInfo.bodyParams().stream()
                .flatMap(param -> context.requestParameterBuilder().buildMethodParameter(param, Frontend.REST).stream())
                .toList();
        return List.of(
                buildAsyncIndividualParamsMethod(methodName, allIndividualParams, bodyType, individualBodyParams,
                        createMethodInfo.parentPathParam(), pathVarNamesStr),
                buildAsyncRequestOverload(manifest, create, endpoint, methodName, bodyType,
                        createMethodInfo.parentPathParam(), createMethodInfo.pathVarParams(), pathVarNamesStr,
                        requestParts));
    }

    private static CreateMethodInfo getCreateMethodInfo(
            AggregateManifest manifest,
            ExecutableElement factoryMethod,
            PrefabContext context,
            Set<String> pathVarNames
    ) {
        var allParams = factoryMethod.getParameters().stream()
                .map(p -> VariableManifest.of(p, context.processingEnvironment()))
                .toList();
        var parentName = CreateServiceWriter.parentFieldName(manifest);
        var parentParam = parentName.flatMap(name ->
                allParams.stream().filter(p -> name.equals(p.name())).findFirst());
        var parentPathParam = parentParam.map(p -> ParameterSpec.builder(String.class, p.name() + "Id").build());
        var pathVarParams = pathVarNames.stream()
                .map(name -> ParameterSpec.builder(String.class, name).build())
                .toList();
        var bodyParams = allParams.stream()
                .filter(p -> parentName.map(name -> !name.equals(p.name())).orElse(true))
                .filter(p -> !pathVarNames.contains(p.name()))
                .toList();
        return new CreateMethodInfo(parentPathParam, pathVarParams, bodyParams);
    }

    private record CreateMethodInfo(
            Optional<ParameterSpec> parentPathParam,
            List<ParameterSpec> pathVarParams,
            List<VariableManifest> bodyParams
    ) {
    }

    private static MethodSpec buildAsyncNoBodyMethod(
            AggregateManifest manifest,
            Create create,
            RestEndpointSettings.Settings endpoint,
            String methodName,
            Optional<ParameterSpec> parentPathParam,
            List<ParameterSpec> pathVarParams,
            String pathVarNamesStr
    ) {
        var method = MethodSpec.methodBuilder(methodName)
                .addModifiers(Modifier.PUBLIC)
                .returns(void.class)
                .addException(Exception.class);
        parentPathParam.ifPresent(method::addParameter);
        method.addParameters(pathVarParams);
        var pathVariables = Stream.of(parentPathParam.map(ParameterSpec::name).orElse(""), pathVarNamesStr)
                .filter(s -> !s.isBlank())
                .collect(Collectors.joining(", "));
        return method.addStatement("""
                        mockMvc.perform($T.$N($L)$L)
                                .andExpect($T.status().isAccepted())""",
                MOCK_MVC_REQUEST_BUILDERS,
                endpoint.method().toLowerCase(),
                asyncPathVariables(manifest, endpoint, pathVariables),
                ControllerUtil.withMockUser(create.security()),
                MOCK_MVC_RESULT_MATCHERS)
                .build();
    }

    private static MethodSpec buildAsyncIndividualParamsMethod(
            String methodName,
            List<ParameterSpec> allIndividualParams,
            ClassName bodyType,
            List<ParameterSpec> individualBodyParams,
            Optional<ParameterSpec> parentPathParam,
            String pathVarNamesStr
    ) {
        var bodyParamNames = TestClientArguments.of(individualBodyParams);
        var hasBody = !individualBodyParams.isEmpty();
        var prefixArgs = Stream.of(
                        parentPathParam.map(ParameterSpec::name).orElse(""),
                        pathVarNamesStr)
                .filter(s -> !s.isBlank())
                .collect(Collectors.joining(", "));
        var builder = MethodSpec.methodBuilder(methodName)
                .addModifiers(Modifier.PUBLIC)
                .returns(void.class)
                .addParameters(allIndividualParams)
                .addException(Exception.class);
        if (hasBody) {
            var serviceCallArgs = prefixArgs.isBlank()
                    ? "new $T(" + bodyParamNames + ")"
                    : prefixArgs + ", new $T(" + bodyParamNames + ")";
            builder.addStatement(methodName + "(" + serviceCallArgs + ")", bodyType);
        } else {
            builder.addStatement("$L($L)", methodName, prefixArgs);
        }
        return builder.build();
    }

    private static MethodSpec buildAsyncRequestOverload(
            AggregateManifest manifest,
            Create create,
            RestEndpointSettings.Settings endpoint,
            String methodName,
            ClassName bodyType,
            Optional<ParameterSpec> parentPathParam,
            List<ParameterSpec> pathVarParams,
            String pathVarNamesStr,
            List<ParameterSpec> requestParts
    ) {
        var createRequest = uncapitalize(manifest.simpleName());
        var method = MethodSpec.methodBuilder(methodName)
                .addModifiers(Modifier.PUBLIC)
                .returns(void.class)
                .addException(Exception.class);
        parentPathParam.ifPresent(method::addParameter);
        method.addParameters(pathVarParams);
        method.addParameter(bodyType, createRequest);
        var pathVariables = Stream.of(parentPathParam.map(ParameterSpec::name).orElse(""), pathVarNamesStr)
                .filter(s -> !s.isBlank())
                .collect(Collectors.joining(", "));
        if (!requestParts.isEmpty()) {
            requestParts.stream().filter(part -> part.type().equals(ClassName.get(MultipartFile.class)))
                    .forEach(part -> method.addStatement("var $NMock = $T.mockMultipartFile($S, $N.$N())",
                            part.name(), TEST_UTIL, part.name(), createRequest, part.name()));
            method.addStatement("var bodyPart = new $T($S, null, jsonMapper.writeValueAsBytes($N), $T.APPLICATION_JSON)",
                    MOCK_PART, "body", createRequest, MediaType.class);
            var parts = requestParts.stream()
                    .filter(part -> part.type().equals(ClassName.get(MultipartFile.class)))
                    .map(part -> CodeBlock.of(".file($NMock)", part.name()))
                    .collect(CodeBlock.joining(""));
            return method.addStatement("""
                            mockMvc.perform($T.multipart($T.valueOf($S), $L)$L
                                    $L.part(bodyPart))
                                    .andExpect($T.status().isAccepted())""",
                            MOCK_MVC_REQUEST_BUILDERS, HttpMethod.class,
                            endpoint.method().toUpperCase(java.util.Locale.ROOT),
                            asyncPathVariables(manifest, endpoint, pathVariables),
                            ControllerUtil.withMockUser(create.security()), parts, MOCK_MVC_RESULT_MATCHERS)
                    .build();
        }
        return method.addStatement("""
                        mockMvc.perform($T.$N($L)$L
                        .contentType($T.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString($L)))
                        .andExpect($T.status().isAccepted())""",
                MOCK_MVC_REQUEST_BUILDERS,
                endpoint.method().toLowerCase(),
                asyncPathVariables(manifest, endpoint, pathVariables),
                ControllerUtil.withMockUser(create.security()),
                MediaType.class,
                createRequest,
                MOCK_MVC_RESULT_MATCHERS)
                .build();
    }

    private static CodeBlock asyncPathVariables(
            AggregateManifest manifest, RestEndpointSettings.Settings endpoint, String pathVariables) {
        return pathVariables.isBlank()
                ? CodeBlock.of("$S", "/" + ControllerUtil.pathOf(manifest) + endpoint.path())
                : CodeBlock.of("$S, $L", "/" + ControllerUtil.pathOf(manifest) + endpoint.path(), pathVariables);
    }

    List<MethodSpec> createMethods(AggregateManifest manifest, ExecutableElement constructor, PrefabContext context) {
        if (constructor.getParameters().isEmpty()) {
            return List.of(createNoBodyMethod(manifest, constructor));
        }
        var create = Objects.requireNonNull(constructor.getAnnotation(Create.class));
        var endpoint = RestEndpointSettings.resolve(constructor, Create.class);
        var pathVarNames = PathVariables.extractFrom(endpoint.path());
        var createMethodInfo = getCreateMethodInfo(manifest, constructor, context, pathVarNames);
        var individualBodyParams = createMethodInfo.bodyParams().stream()
                .flatMap(param -> context.requestParameterBuilder().buildTestClientParameter(param, Frontend.REST).stream())
                .toList();
        var allIndividualParams = Stream.concat(
                        Stream.concat(
                                createMethodInfo.parentPathParam().stream(),
                                createMethodInfo.pathVarParams().stream()),
                        individualBodyParams.stream())
                .toList();
        var pathVarNamesStr = createMethodInfo.pathVarParams().stream().map(ParameterSpec::name).collect(Collectors.joining(", "));
        if (createMethodInfo.bodyParams().isEmpty()) {
            var method = MethodSpec.methodBuilder("create" + manifest.simpleName())
                    .addModifiers(Modifier.PUBLIC).returns(String.class).addException(Exception.class);
            createMethodInfo.parentPathParam().ifPresent(method::addParameter);
            method.addParameters(createMethodInfo.pathVarParams());
            var pathVariables = Stream.of(createMethodInfo.parentPathParam().map(ParameterSpec::name).orElse(""),
                            pathVarNamesStr)
                    .filter(s -> !s.isBlank()).collect(Collectors.joining(", "));
            return List.of(withoutRequestBody(manifest, method, create, endpoint, pathVariables));
        }
        var bodyType = bodyType(manifest, constructor, context, pathVarNames, "Create" + manifest.simpleName());
        return List.of(
                createIndividualParamsMethod(manifest, allIndividualParams, createMethodInfo.parentPathParam().isPresent(),
                        pathVarNamesStr, createMethodInfo.bodyParams(), bodyType),
                createRequestOverload(manifest, constructor, context, endpoint, createMethodInfo.parentPathParam(),
                        createMethodInfo.pathVarParams(), pathVarNamesStr, bodyType));
    }

    MethodSpec baseCreateMethodForPolymorphic(
            PolymorphicAggregateManifest polymorphic,
            List<Map.Entry<AggregateManifest, ExecutableElement>> entries,
            String methodName,
            ClassName restRequestType,
            Set<String> pathVariableNames,
            PrefabContext context
    ) {
        var constructor = entries.getFirst().getValue();
        var create = Objects.requireNonNull(constructor.getAnnotation(Create.class));
        var endpoint = RestEndpointSettings.resolve(constructor, Create.class);
        var path = "/" + ControllerUtil.pathOf(polymorphic) + endpoint.path();
        var method = MethodSpec.methodBuilder(methodName)
                .addModifiers(Modifier.PUBLIC)
                .returns(String.class)
                .addException(Exception.class);
        polymorphic.parent().ifPresent(parent -> method.addParameter(String.class, parent.name()));
        pathVariableNames.forEach(name -> method.addParameter(String.class, name));
        method.addParameter(restRequestType, "request");
        var pathExpressionBuilder = CodeBlock.builder().add("$S", path);
        polymorphic.parent().ifPresent(parent -> pathExpressionBuilder.add(", $L", parent.name()));
        pathVariableNames.forEach(name -> pathExpressionBuilder.add(", $L", name));
        var pathExpression = pathExpressionBuilder.build();
        var occupiedNames = new HashSet<>(pathVariableNames);
        polymorphic.parent().ifPresent(parent -> occupiedNames.add(parent.name()));
        occupiedNames.add("request");
        var uploadName = uniqueName("upload", occupiedNames);
        occupiedNames.add(uploadName);
        var resultName = uniqueName("multipartResult", occupiedNames);
        for (var entry : entries) {
            var parts = PolymorphicCreateParts.of(entry, context);
            if (parts.isEmpty()) {
                continue;
            }
            var variant = restRequestType.nestedClass("Create" + leafName(entry.getKey().simpleName()) + "Request");
            var files = CodeBlock.builder();
            parts.forEach(part -> files.add(".file($T.mockMultipartFile($S, $N.$N()))",
                    TEST_UTIL, part.name(), uploadName, part.name()));
            method.beginControlFlow("if (request instanceof $T $N)", variant, uploadName)
                    .addStatement("""
                                    var $N = mockMvc.perform($T.multipart($T.valueOf($S), $L)$L$L
                                        .part(new $T($S, null, jsonMapper.writeValueAsBytes(request), $T.APPLICATION_JSON)))
                                        .andExpect($T.status().isCreated())""",
                            resultName, MOCK_MVC_REQUEST_BUILDERS, HttpMethod.class,
                            endpoint.method().toUpperCase(java.util.Locale.ROOT), pathExpression,
                            ControllerUtil.withMockUser(create.security()), files.build(), MOCK_PART, "body",
                            MediaType.class, MOCK_MVC_RESULT_MATCHERS)
                    .addStatement("return $T.idOf($N)", TEST_UTIL, resultName)
                    .endControlFlow();
        }
        var jsonResultName = uniqueName("result", occupiedNames);
        return method.addStatement("""
                                var $N = mockMvc.perform($T.$N($L)$L
                                .contentType($T.APPLICATION_JSON)
                                .content(jsonMapper.writeValueAsString(request)))
                                .andExpect($T.status().isCreated())""",
                        jsonResultName,
                        MOCK_MVC_REQUEST_BUILDERS,
                        endpoint.method().toLowerCase(),
                        pathExpression,
                        ControllerUtil.withMockUser(create.security()),
                        MediaType.class,
                        MOCK_MVC_RESULT_MATCHERS)
                .addStatement("return $T.idOf($N)", TEST_UTIL, jsonResultName)
                .build();
    }

    List<MethodSpec> createMethodsForPolymorphicUnion(
            PolymorphicAggregateManifest polymorphic,
            Map.Entry<AggregateManifest, ExecutableElement> entry,
            PrefabContext context,
            String methodName,
            String requestTypeName,
            Set<String> pathVariableNames
    ) {
        var leafName = leafName(entry.getKey().simpleName());
        var parentName = polymorphic.parent().map(VariableManifest::name);
        var individualParams = individualParamsExcludingParent(
                entry.getValue(), context, parentName, pathVariableNames);
        var pathParams = pathVariableNames.stream()
                .map(name -> ParameterSpec.builder(String.class, name).build())
                .toList();
        return List.of(createUnionIndividualParamsMethod(
                polymorphic, leafName, individualParams, pathParams, methodName, requestTypeName));
    }

    private static MethodSpec createUnionIndividualParamsMethod(
            PolymorphicAggregateManifest polymorphic,
            String leafName,
            List<ParameterSpec> individualParams,
            List<ParameterSpec> pathParams,
            String methodName,
            String requestTypeName
    ) {
        var requestClass = ClassName.get(polymorphic.packageName() + ".infrastructure.http", requestTypeName);
        var nestedClass = requestClass.nestedClass(
                "Create%sRequest".formatted(leafName));
        var parentParam = polymorphic.parent()
                .map(parent -> ParameterSpec.builder(String.class, parent.name()).build());
        var bodyParamNames = TestClientArguments.of(individualParams);
        var callArgs = CodeBlock.builder();
        parentParam.ifPresent(parameter -> callArgs.add("$N, ", parameter.name()));
        pathParams.forEach(parameter -> callArgs.add("$N, ", parameter.name()));
        callArgs.add("new $T($L)", nestedClass, bodyParamNames);
        var allParams = Stream.concat(Stream.concat(parentParam.stream(), pathParams.stream()), individualParams.stream())
                .toList();
        return MethodSpec.methodBuilder("create" + leafName)
                .addModifiers(Modifier.PUBLIC)
                .returns(String.class)
                .addParameters(allParams)
                .addException(Exception.class)
                .addStatement("return $N($L)", methodName, callArgs.build())
                .build();
    }

    List<MethodSpec> createMethodsForPolymorphic(
            PolymorphicAggregateManifest polymorphic,
            AggregateManifest subtype,
            ExecutableElement constructor,
            PrefabContext context
    ) {
        var leafName = leafName(subtype.simpleName());
        var create = Objects.requireNonNull(constructor.getAnnotation(Create.class));
        var endpoint = RestEndpointSettings.resolve(constructor, Create.class);
        var parentName = polymorphic.parent().map(VariableManifest::name);
        var pathVariables = PathVariables.extractFrom(endpoint.path());
        var individualParams = individualParamsExcludingParent(constructor, context, parentName, pathVariables);
        var pathParams = pathVariables.stream()
                .map(name -> ParameterSpec.builder(String.class, name).build())
                .toList();
        var path = "/" + ControllerUtil.pathOf(polymorphic) + endpoint.path();
        if (individualParams.isEmpty()) {
            return List.of(createNoBodyMethodForPolymorphic(polymorphic, leafName, create, endpoint, pathParams));
        }
        var bodyType = bodyType(subtype, constructor, context, pathVariables, "Create" + leafName);
        var requestParts = constructor.getParameters().stream()
                .map(parameter -> VariableManifest.of(parameter, context.processingEnvironment()))
                .filter(parameter -> parentName.map(name -> !name.equals(parameter.name())).orElse(true))
                .filter(parameter -> !pathVariables.contains(parameter.name()))
                .flatMap(parameter -> context.requestParameterBuilder()
                        .buildMethodParameter(parameter, Frontend.REST).stream())
                .toList();
        return List.of(createPolymorphicIndividualParamsMethod(
                polymorphic, leafName, individualParams, pathParams, path, create, endpoint, bodyType, requestParts));
    }

    private static MethodSpec createPolymorphicIndividualParamsMethod(
            PolymorphicAggregateManifest polymorphic,
            String leafName,
            List<ParameterSpec> individualParams,
            List<ParameterSpec> pathParams,
            String path,
            Create create,
            RestEndpointSettings.Settings endpoint,
            ClassName bodyType,
            List<ParameterSpec> requestParts
    ) {
        var parentParam = polymorphic.parent()
                .map(parent -> ParameterSpec.builder(String.class, parent.name()).build());
        var bodyParamNames = TestClientArguments.of(individualParams);
        var allParams = Stream.concat(Stream.concat(parentParam.stream(), pathParams.stream()), individualParams.stream())
                .toList();
        var pathExpression = CodeBlock.builder().add("$S", path);
        parentParam.ifPresent(parent -> pathExpression.add(", $N", parent.name()));
        pathParams.forEach(parameter -> pathExpression.add(", $N", parameter.name()));
        var method = MethodSpec.methodBuilder("create" + leafName)
                .addModifiers(Modifier.PUBLIC)
                .returns(String.class)
                .addParameters(allParams)
                .addException(Exception.class);
        if (!requestParts.isEmpty()) {
            var parameterNames = allParams.stream().map(ParameterSpec::name).collect(Collectors.toSet());
            var bodyName = uniqueName("httpBody", parameterNames);
            method.addStatement("var $N = new $T($L)", bodyName, bodyType, bodyParamNames);
            var files = CodeBlock.builder();
            for (var part : requestParts) {
                if (part.type().equals(ClassName.get(MultipartFile.class))) {
                    files.add(".file($T.mockMultipartFile($S, $N.$N()))", TEST_UTIL, part.name(), bodyName,
                            part.name());
                }
            }
            return method.addStatement("""
                                    var result = mockMvc.perform($T.multipart($T.valueOf($S), $L)$L$L
                                        .part(new $T($S, null, jsonMapper.writeValueAsBytes($N), $T.APPLICATION_JSON)))
                                        .andExpect($T.status().isCreated())""",
                            MOCK_MVC_REQUEST_BUILDERS, HttpMethod.class,
                            endpoint.method().toUpperCase(java.util.Locale.ROOT), pathExpression.build(),
                            ControllerUtil.withMockUser(create.security()), files.build(), MOCK_PART, "body", bodyName,
                            MediaType.class, MOCK_MVC_RESULT_MATCHERS)
                    .addStatement("return $T.idOf(result)", TEST_UTIL)
                    .build();
        }
        return method.addStatement("""
                                var result = mockMvc.perform($T.$N($L)$L
                                .contentType($T.APPLICATION_JSON)
                                .content(jsonMapper.writeValueAsString(new $T($L))))
                                .andExpect($T.status().isCreated())""",
                        MOCK_MVC_REQUEST_BUILDERS,
                        endpoint.method().toLowerCase(),
                        pathExpression.build(),
                        ControllerUtil.withMockUser(create.security()),
                        MediaType.class,
                        bodyType,
                        bodyParamNames,
                        MOCK_MVC_RESULT_MATCHERS)
                .addStatement("return $T.idOf(result)", TEST_UTIL)
                .build();
    }

    private List<ParameterSpec> individualParamsExcludingParent(
            ExecutableElement constructor,
            PrefabContext context,
            Optional<String> parentName,
            Set<String> excludedNames
    ) {
        return constructor.getParameters().stream()
                .map(param -> VariableManifest.of(param, context.processingEnvironment()))
                .filter(p -> parentName.map(n -> !n.equals(p.name())).orElse(true))
                .filter(p -> !excludedNames.contains(p.name()))
                .flatMap(param -> context.requestParameterBuilder().buildTestClientParameter(param, Frontend.REST).stream())
                .toList();
    }

    private MethodSpec createIndividualParamsMethod(
            AggregateManifest manifest,
            List<ParameterSpec> allIndividualParams,
            boolean hasParentPathParam,
            String pathVarNamesStr,
            List<VariableManifest> bodyParams,
            ClassName bodyType
    ) {
        var bodyParamNames = bodyParams.stream()
                .flatMap(p -> {
                    var spec = allIndividualParams.stream()
                            .filter(ps -> ps.name().equals(p.name()) || ps.name().equals(p.name() + "Id"))
                            .findFirst();
                    return spec.map(TestClientArguments::of).stream();
                })
                .collect(Collectors.joining(", "));
        var hasBodyParams = !bodyParams.isEmpty();
        var prefixArgs = Stream.of(
                        hasParentPathParam ? allIndividualParams.getFirst().name() : null,
                        pathVarNamesStr.isBlank() ? null : pathVarNamesStr)
                .filter(s -> s != null && !s.isBlank())
                .collect(Collectors.joining(", "));
        var builder = MethodSpec.methodBuilder("create" + manifest.simpleName())
                .addModifiers(Modifier.PUBLIC)
                .returns(String.class)
                .addParameters(allIndividualParams)
                .addException(Exception.class);
        if (hasBodyParams) {
            var serviceCallArgs = prefixArgs.isBlank()
                    ? "new $T(" + bodyParamNames + ")"
                    : prefixArgs + ", new $T(" + bodyParamNames + ")";
            builder.addStatement("return create$L(" + serviceCallArgs + ")", manifest.simpleName(), bodyType);
        } else {
            var serviceCallArgs = prefixArgs.isBlank() ? "" : prefixArgs;
            builder.addStatement("return create$L($L)", manifest.simpleName(), serviceCallArgs);
        }
        return builder.build();
    }

    private MethodSpec createRequestOverload(
            AggregateManifest manifest,
            ExecutableElement constructor,
            PrefabContext context,
            RestEndpointSettings.Settings endpoint,
            Optional<ParameterSpec> parentPathParam,
            List<ParameterSpec> pathVarParams,
            String pathVarNamesStr,
            ClassName bodyType
    ) {
        var create = Objects.requireNonNull(constructor.getAnnotation(Create.class));
        var createRequest = uncapitalize(manifest.simpleName());
        var parentName = CreateServiceWriter.parentFieldName(manifest);
        var requestParts = Stream.concat(constructor.getParameters().stream()
                        .map(p -> VariableManifest.of(p, context.processingEnvironment()))
                        .filter(p -> parentName.map(n -> !n.equals(p.name())).orElse(true))
                        .filter(p -> !PathVariables.extractFrom(endpoint.path()).contains(p.name()))
                        .flatMap(parameter -> context.requestParameterBuilder()
                                .buildMethodParameter(parameter, Frontend.REST)
                                .stream()),
                Stream.of(ParameterSpec.builder(bodyType, createRequest).build())
        ).toList();
        var method = MethodSpec.methodBuilder("create" + manifest.simpleName())
                .addModifiers(Modifier.PUBLIC)
                .returns(String.class)
                .addException(Exception.class);
        parentPathParam.ifPresent(method::addParameter);
        method.addParameters(pathVarParams);
        method.addParameter(bodyType, createRequest);
        var pathVariables = Stream.of(
                        parentPathParam.map(ParameterSpec::name).orElse(""),
                        pathVarNamesStr)
                .filter(s -> !s.isBlank())
                .collect(Collectors.joining(", "));
        if (requestParts.size() == 1) {
            return withRequestBody(manifest, method, create, endpoint, pathVariables, createRequest);
        } else {
            return withMultipart(manifest, method, create, endpoint, pathVariables, createRequest, requestParts);
        }
    }

    private static ClassName bodyType(AggregateManifest manifest, ExecutableElement operation, PrefabContext context,
            Set<String> paths, String baseName) {
        var params = operation.getParameters().stream()
                .map(parameter -> VariableManifest.of(parameter, context.processingEnvironment())).toList();
        var input = new RestOperationInput(params, CreateServiceWriter.parentFieldName(manifest),
                ServiceKeys.names(operation), paths, context);
        return input.needsAdapter()
                ? ClassName.get(manifest.packageName() + ".infrastructure.http", baseName + "HttpRequest")
                : ClassName.get(manifest.packageName() + ".application", baseName + "Request");
    }

    private MethodSpec createNoBodyMethod(AggregateManifest manifest, ExecutableElement constructor) {
        var create = Objects.requireNonNull(constructor.getAnnotation(Create.class));
        var endpoint = RestEndpointSettings.resolve(constructor, Create.class);
        var method = MethodSpec.methodBuilder("create" + manifest.simpleName())
                .addModifiers(Modifier.PUBLIC)
                .returns(String.class)
                .addException(Exception.class);
        manifest.parent().ifPresent(parent -> method.addParameter(String.class, parent.name()));
        var pathVariables = manifest.parent()
                .map(VariableManifest::name)
                .orElse("");
        return withoutRequestBody(manifest, method, create, endpoint, pathVariables);
    }

    private static MethodSpec withoutRequestBody(
            AggregateManifest manifest, MethodSpec.Builder method, Create create,
            RestEndpointSettings.Settings endpoint, String pathVariables) {
        return method.addStatement("""
                                var result = mockMvc.perform($T.$N($L)$L)
                                        .andExpect($T.status().isCreated())""",
                        MOCK_MVC_REQUEST_BUILDERS,
                        endpoint.method().toLowerCase(),
                        pathVariables(manifest, endpoint, pathVariables),
                        ControllerUtil.withMockUser(create.security()),
                        MOCK_MVC_RESULT_MATCHERS)
                .addStatement("return $T.idOf(result)", TEST_UTIL)
                .build();
    }

    private static MethodSpec withRequestBody(
            AggregateManifest manifest,
            MethodSpec.Builder method,
            Create create,
            RestEndpointSettings.Settings endpoint,
            String pathVariables,
            String createRequest
    ) {
        return method.addStatement("""
                                var result = mockMvc.perform($T.$N($L)$L
                                .contentType($T.APPLICATION_JSON)
                                .content(jsonMapper.writeValueAsString($L)))
                                .andExpect($T.status().isCreated())""",
                        MOCK_MVC_REQUEST_BUILDERS,
                        endpoint.method().toLowerCase(),
                        pathVariables(manifest, endpoint, pathVariables),
                        ControllerUtil.withMockUser(create.security()),
                        MediaType.class,
                        createRequest,
                        MOCK_MVC_RESULT_MATCHERS)
                .addStatement("return $T.idOf(result)", TEST_UTIL)
                .build();
    }

    private static MethodSpec withMultipart(
            AggregateManifest manifest,
            MethodSpec.Builder method,
            Create create,
            RestEndpointSettings.Settings endpoint,
            String pathVariables,
            String createRequest,
            List<ParameterSpec> requestParts
    ) {
        requestParts.forEach(part -> {
            if (part.type().equals(ClassName.get(MultipartFile.class))) {
                method.addStatement("var $LMock = $T.mockMultipartFile($S, $L.$L())",
                        part.name(),
                        TEST_UTIL,
                        part.name(),
                        createRequest,
                        part.name());
            } else {
                method.addStatement(
                        "var bodyPart = new $T($S, null, jsonMapper.writeValueAsBytes($L), $T.APPLICATION_JSON)",
                        MOCK_PART,
                        "body",
                        createRequest,
                        MediaType.class);
            }
        });
        return method.addStatement("""
                                var result = mockMvc.perform($T.multipart($T.$N, $L)$L
                                    $L
                                ).andExpect($T.status().isCreated())""",
                        MOCK_MVC_REQUEST_BUILDERS,
                        HttpMethod.class,
                        endpoint.method().toUpperCase(java.util.Locale.ROOT),
                        pathVariables(manifest, endpoint, pathVariables),
                        ControllerUtil.withMockUser(create.security()),
                        requestParts.stream().map(part -> {
                            if (part.type().equals(ClassName.get(MultipartFile.class))) {
                                return ".file(%sMock)".formatted(part.name());
                            } else {
                                return ".part(bodyPart)";
                            }
                        }).collect(Collectors.joining("\n")),
                        MOCK_MVC_RESULT_MATCHERS)
                .addStatement("return $T.idOf(result)", TEST_UTIL)
                .build();
    }

    private static CodeBlock pathVariables(
            AggregateManifest manifest, RestEndpointSettings.Settings endpoint, String pathVariables) {
        return pathVariables.isBlank()
                ? CodeBlock.of("$S", "/" + ControllerUtil.pathOf(manifest) + endpoint.path())
                : CodeBlock.of("$S, $L", "/" + ControllerUtil.pathOf(manifest) + endpoint.path(),
                        pathVariables);
    }


    private static MethodSpec createNoBodyMethodForPolymorphic(
            PolymorphicAggregateManifest polymorphic,
            String leafName,
            Create create,
            RestEndpointSettings.Settings endpoint,
            List<ParameterSpec> pathParams
    ) {
        var path = "/" + ControllerUtil.pathOf(polymorphic) + endpoint.path();
        var method = MethodSpec.methodBuilder("create" + leafName)
                .addModifiers(Modifier.PUBLIC)
                .returns(String.class)
                .addException(Exception.class);
        polymorphic.parent().ifPresent(parent -> method.addParameter(String.class, parent.name()));
        method.addParameters(pathParams);
        var pathExpression = CodeBlock.builder().add("$S", path);
        polymorphic.parent().ifPresent(parent -> pathExpression.add(", $N", parent.name()));
        pathParams.forEach(parameter -> pathExpression.add(", $N", parameter.name()));
        return method.addStatement("""
                                var result = mockMvc.perform($T.$N($L)$L)
                                        .andExpect($T.status().isCreated())""",
                        MOCK_MVC_REQUEST_BUILDERS,
                        endpoint.method().toLowerCase(),
                        pathExpression.build(),
                        ControllerUtil.withMockUser(create.security()),
                        MOCK_MVC_RESULT_MATCHERS)
                .addStatement("return $T.idOf(result)", TEST_UTIL)
                .build();
    }


    private static String leafName(String simpleName) {
        var dotIndex = simpleName.lastIndexOf('.');
        return dotIndex >= 0 ? simpleName.substring(dotIndex + 1) : simpleName;
    }

    private static String uniqueName(String name, Set<String> occupied) {
        while (occupied.contains(name)) {
            name += "Value";
        }
        return name;
    }
}
