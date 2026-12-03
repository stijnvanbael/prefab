package be.appify.prefab.processor.rest.update;

import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.PathVariables;
import be.appify.prefab.processor.rest.RestOperationInput;
import be.appify.prefab.processor.rest.TestClientArguments;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.lang.model.element.Modifier;

import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;

import static be.appify.prefab.processor.TestClasses.MOCK_MVC_REQUEST_BUILDERS;
import static be.appify.prefab.processor.TestClasses.MOCK_MVC_RESULT_MATCHERS;
import static be.appify.prefab.processor.TestClasses.MOCK_PART;
import static be.appify.prefab.processor.TestClasses.TEST_UTIL;
import static org.apache.commons.lang3.StringUtils.capitalize;
import static org.apache.commons.lang3.StringUtils.uncapitalize;

class UpdateTestClientWriter {
    List<MethodSpec> updateMethods(
            AggregateManifest manifest,
            UpdateManifest update,
            PrefabContext context
    ) {
        var parentPathVariables = manifest.parent().stream()
                .map(parent -> "%sId".formatted(uncapitalize(parent.name())))
                .collect(Collectors.joining(", "));
        var pathVariables = PathVariables.extractFrom(update.path());
        var keys = update.pathParameters().stream().map(VariableManifest::name).collect(Collectors.toSet());
        var input = new RestOperationInput(update.parameters(), manifest.parent().map(VariableManifest::name),
                keys, pathVariables, context);
        var pathVarParams = pathVariables.stream()
                .map(name -> ParameterSpec.builder(String.class, name).build())
                .toList();
        var annotationPathVarNames = pathVariables.stream()
                .collect(Collectors.joining(", "));
        var bodyType = ClassName.get(
                manifest.packageName() + (input.needsAdapter() ? ".infrastructure.http" : ".application"),
                "%s%s%sRequest".formatted(
                        manifest.simpleName(),
                        capitalize(update.operationName()),
                        input.needsAdapter() ? "Http" : ""));
        var individualParams = input.body().stream()
                .flatMap(parameter -> context.requestParameterBuilder().buildTestClientParameter(parameter, Frontend.REST).stream())
                .toList();
        var requestParts = Stream.concat(input.body().stream()
                        .flatMap(parameter -> context.requestParameterBuilder()
                                .buildMethodParameter(parameter, Frontend.REST)
                                .stream()),
                !input.body().isEmpty()
                        ? Stream.of(ParameterSpec.builder(bodyType, "request").build())
                        : Stream.empty()
        ).toList();

        if (input.body().isEmpty()) {
            return List.of(buildNoBodyMethod(manifest, update, parentPathVariables, pathVarParams, annotationPathVarNames));
        }
        return List.of(
                buildIndividualParamsMethod(manifest, update, parentPathVariables, pathVarParams,
                        annotationPathVarNames, bodyType, individualParams),
                buildRequestOverload(manifest, update, parentPathVariables, pathVarParams,
                        annotationPathVarNames, bodyType, requestParts));
    }

    private static MethodSpec buildNoBodyMethod(
            AggregateManifest manifest,
            UpdateManifest update,
            String parentPathVariables,
            List<ParameterSpec> pathVarParams,
            String annotationPathVarNames
    ) {
        var method = buildRequestMethod(manifest, update, parentPathVariables, pathVarParams)
                .addException(Exception.class);
        return withRequestBody(manifest, update, method, parentPathVariables, annotationPathVarNames, false);
    }

    private static MethodSpec.Builder buildRequestMethod(AggregateManifest manifest, UpdateManifest update, String parentPathVariables, List<ParameterSpec> pathVarParams) {
        var method = MethodSpec.methodBuilder(update.operationName())
                .addModifiers(Modifier.PUBLIC)
                .returns(void.class)
                .addParameter(String.class, "id");
        if (!parentPathVariables.isBlank()) {
            method.addParameters(manifest.parent().stream()
                    .map(parent -> ParameterSpec.builder(String.class,
                            "%sId".formatted(uncapitalize(parent.name()))).build())
                    .toList());
        }
        method.addParameters(pathVarParams);
        return method;
    }

    private static MethodSpec buildIndividualParamsMethod(
            AggregateManifest manifest,
            UpdateManifest update,
            String parentPathVariables,
            List<ParameterSpec> pathVarParams,
            String annotationPathVarNames,
            ClassName bodyType,
            List<ParameterSpec> individualParams
    ) {
        var method = buildRequestMethod(manifest, update, parentPathVariables, pathVarParams)
                .addParameters(individualParams)
                .addException(Exception.class);
        var idAndParentAndPathVarArgs = buildIdAndExtras(parentPathVariables, annotationPathVarNames);
        method.addStatement("$L($L, new $T($L))",
                update.operationName(),
                idAndParentAndPathVarArgs,
                bodyType,
                TestClientArguments.of(individualParams));
        return method.build();
    }

    private static String buildIdAndExtras(String parentPathVariables, String annotationPathVarNames) {
        return Stream.of("id", parentPathVariables, annotationPathVarNames)
                .filter(s -> !s.isBlank())
                .collect(Collectors.joining(", "));
    }

    private static MethodSpec buildRequestOverload(
            AggregateManifest manifest,
            UpdateManifest update,
            String parentPathVariables,
            List<ParameterSpec> pathVarParams,
            String annotationPathVarNames,
            ClassName bodyType,
            List<ParameterSpec> requestParts
    ) {
        var method = buildRequestMethod(manifest, update, parentPathVariables, pathVarParams)
                .addParameter(bodyType, "request")
                .addException(Exception.class);
        if (requestParts.size() <= 1) {
            return withRequestBody(manifest, update, method, parentPathVariables, annotationPathVarNames, true);
        } else {
            return withMultipart(manifest, update, method, parentPathVariables, annotationPathVarNames, requestParts);
        }
    }

    private static MethodSpec withRequestBody(
            AggregateManifest manifest,
            UpdateManifest update,
            MethodSpec.Builder method,
            String parentPathVariables,
            String annotationPathVarNames,
            boolean hasBody
    ) {
        var statusMatcher = update.asyncCommit() ? "isAccepted()" : "isOk()";
        var annotationPathVarSuffix = annotationPathVarNames.isBlank() ? "" : ", " + annotationPathVarNames;
        return method.addStatement("""
                                mockMvc.perform($T.$N($L, id$L)$L
                                        .contentType($T.APPLICATION_JSON)
                                        $L
                                        .andExpect($T.status().$L)""",
                        MOCK_MVC_REQUEST_BUILDERS,
                        update.method().toLowerCase(),
                        pathVariables(manifest, update, parentPathVariables),
                        annotationPathVarSuffix,
                        ControllerUtil.withMockUser(update.security()),
                        MediaType.class,
                        hasBody ? ".content(jsonMapper.writeValueAsString(request)))" : ")",
                        MOCK_MVC_RESULT_MATCHERS,
                        statusMatcher)
                .build();
    }

    private static MethodSpec withMultipart(
            AggregateManifest manifest,
            UpdateManifest update,
            MethodSpec.Builder method,
            String parentPathVariables,
            String annotationPathVarNames,
            List<ParameterSpec> requestParts
    ) {
        requestParts.forEach(part -> {
            if (part.type().equals(ClassName.get(MultipartFile.class))) {
                method.addStatement("var $LMock = $T.mockMultipartFile($S, request.$L())",
                        part.name(),
                        TEST_UTIL,
                        part.name(),
                        part.name());
            } else {
                method.addStatement(
                        "var bodyPart = new $T($S, null, jsonMapper.writeValueAsBytes(request), $T.APPLICATION_JSON)",
                        MOCK_PART,
                        "body",
                        MediaType.class);
            }
        });
        var statusMatcher = update.asyncCommit() ? "isAccepted()" : "isOk()";
        var annotationPathVarSuffix = annotationPathVarNames.isBlank() ? "" : ", " + annotationPathVarNames;
        return method.addStatement("""
                                mockMvc.perform($T.multipart($T.valueOf($S), $L, id$L)$L
                                        $L
                                        ).andExpect($T.status().$L)""",
                        MOCK_MVC_REQUEST_BUILDERS,
                        HttpMethod.class,
                        update.method().toUpperCase(Locale.ROOT),
                        pathVariables(manifest, update, parentPathVariables),
                        annotationPathVarSuffix,
                        ControllerUtil.withMockUser(update.security()),
                        requestParts.stream()
                                .map(part -> {
                                    if (part.type().equals(ClassName.get(MultipartFile.class))) {
                                        return CodeBlock.of(".file($LMock)", part.name());
                                    } else {
                                        return CodeBlock.of(".part(bodyPart)");
                                    }
                                })
                                .reduce(CodeBlock.builder(), CodeBlock.Builder::add, (a, b) -> a)
                                .build(),
                        MOCK_MVC_RESULT_MATCHERS,
                        statusMatcher)
                .build();
    }

    private static CodeBlock pathVariables(AggregateManifest manifest, UpdateManifest update, String parentPathVariables) {
        return parentPathVariables.isBlank()
                ? CodeBlock.of("$S", "/" + ControllerUtil.pathOf(manifest) + "/{id}" + update.path())
                : CodeBlock.of("$S, $L",
                        "/" + ControllerUtil.pathOf(manifest) + "/{id}" + update.path(),
                        parentPathVariables);
    }

    MethodSpec baseUpdateMethodForPolymorphic(
            PolymorphicAggregateManifest polymorphic,
            List<Map.Entry<AggregateManifest, UpdateManifest>> entries,
            String methodName,
            ClassName restRequestType,
            List<String> pathVariables,
            PrefabContext context
    ) {
        var update = entries.getFirst().getValue();
        var rawPath = "/" + ControllerUtil.pathOf(polymorphic) + "/{id}" + update.path();
        var pathBuilder = CodeBlock.builder().add("$S", rawPath);
        polymorphic.parent().ifPresent(parent -> pathBuilder.add(", $L", parent.name()));
        pathBuilder.add(", id");
        pathVariables.forEach(name -> pathBuilder.add(", $L", name));
        var method = MethodSpec.methodBuilder(methodName)
                .addModifiers(Modifier.PUBLIC)
                .returns(void.class)
                .addParameter(String.class, "id");
        polymorphic.parent().ifPresent(parent -> method.addParameter(String.class, parent.name()));
        pathVariables.forEach(name -> method.addParameter(String.class, name));
        method.addParameter(restRequestType, "request").addException(Exception.class);
        var occupied = new HashSet<>(pathVariables);
        occupied.addAll(List.of("id", "request"));
        polymorphic.parent().ifPresent(parent -> occupied.add(parent.name()));
        var uploadName = uniqueName("upload", occupied);
        for (var entry : entries) {
            var parts = PolymorphicUpdateParts.of(entry, context);
            if (parts.isEmpty()) {
                continue;
            }
            var variant = restRequestType.nestedClass(
                    leafName(entry.getKey().simpleName()) + capitalize(update.operationName()) + "Request");
            var files = CodeBlock.builder();
            parts.forEach(part -> files.add(".file($T.mockMultipartFile($S, $N.$N()))",
                    TEST_UTIL, part.name(), uploadName, part.name()));
            method.beginControlFlow("if (request instanceof $T $N)", variant, uploadName)
                    .addStatement("""
                                    mockMvc.perform($T.multipart($T.valueOf($S), $L)$L$L
                                        .part(new $T($S, null, jsonMapper.writeValueAsBytes(request), $T.APPLICATION_JSON)))
                                        .andExpect($T.status().isOk())""",
                            MOCK_MVC_REQUEST_BUILDERS, HttpMethod.class, update.method().toUpperCase(Locale.ROOT),
                            pathBuilder.build(), ControllerUtil.withMockUser(update.security()), files.build(),
                            MOCK_PART, "body", MediaType.class, MOCK_MVC_RESULT_MATCHERS)
                    .addStatement("return")
                    .endControlFlow();
        }
        return method.addStatement("""
                                mockMvc.perform($T.$N($L)$L
                                        .contentType($T.APPLICATION_JSON)
                                        .content(jsonMapper.writeValueAsString(request)))
                                        .andExpect($T.status().isOk())""",
                        MOCK_MVC_REQUEST_BUILDERS,
                        update.method().toLowerCase(),
                        pathBuilder.build(),
                        ControllerUtil.withMockUser(update.security()),
                        org.springframework.http.MediaType.class,
                        MOCK_MVC_RESULT_MATCHERS)
                .build();
    }

    List<MethodSpec> updateMethodsForPolymorphicUnion(
            PolymorphicAggregateManifest polymorphic,
            Map.Entry<AggregateManifest, UpdateManifest> entry,
            PrefabContext context,
            String methodName,
            String requestTypeName,
            List<String> pathVariables
    ) {
        var leafName = leafName(entry.getKey().simpleName());
        var update = entry.getValue();
        var opName = capitalize(update.operationName());
        var requestClass = ClassName.get(polymorphic.packageName() + ".infrastructure.http", requestTypeName);
        var nestedClass = requestClass.nestedClass(
                "%s%sRequest".formatted(leafName, opName));
        var flatClass = ClassName.get(polymorphic.packageName() + ".application",
                "%s%sRequest".formatted(leafName, opName));
        var operationMethodName = uncapitalize(leafName + opName);
        var routeParams = pathVariables.stream()
                .map(name -> ParameterSpec.builder(String.class, name).build())
                .toList();
        var keys = update.pathParameters().stream().map(VariableManifest::name).collect(Collectors.toSet());
        var input = new RestOperationInput(update.parameters(), entry.getKey().parent().map(VariableManifest::name),
                keys, Set.copyOf(pathVariables), context);
        if (input.needsAdapter()) {
            var bodyParams = input.body().stream()
                    .flatMap(parameter -> context.requestParameterBuilder()
                            .buildTestClientParameter(parameter, Frontend.REST).stream())
                    .toList();
            return List.of(buildIndividualParamsDelegateMethod(
                    polymorphic, operationMethodName, nestedClass, bodyParams, routeParams, methodName));
        }
        if (update.requestParameters().isEmpty()) {
            var method = MethodSpec.methodBuilder(operationMethodName)
                    .addModifiers(Modifier.PUBLIC)
                    .returns(void.class)
                    .addParameter(String.class, "id");
            polymorphic.parent().ifPresent(parent -> method.addParameter(String.class, parent.name()));
            method.addParameters(routeParams);
            var callArgs = polymorphicCallArguments(
                    polymorphic, routeParams, CodeBlock.of("new $T()", nestedClass));
            return List.of(method.addException(Exception.class)
                    .addStatement("$L(id, $L)", methodName, callArgs)
                    .build());
        }
        var individualParams = update.requestParameters().stream()
                .flatMap(parameter -> context.requestParameterBuilder().buildTestClientParameter(parameter, Frontend.REST).stream())
                .toList();
        var paramAccess = update.requestParameters().stream()
                .map(p -> "request." + p.name() + "()")
                .collect(Collectors.joining(", "));

        var convenienceMethod = buildIndividualParamsDelegateMethod(
                polymorphic, operationMethodName, flatClass, individualParams, routeParams, operationMethodName);

        var wrapperBuilder = MethodSpec.methodBuilder(operationMethodName)
                .addModifiers(Modifier.PUBLIC)
                .returns(void.class)
                .addParameter(String.class, "id");
        polymorphic.parent().ifPresent(parent -> wrapperBuilder.addParameter(String.class, parent.name()));
        wrapperBuilder.addParameters(routeParams);
        var callArgs = polymorphicCallArguments(
                polymorphic, routeParams, CodeBlock.of("new $T($L)", nestedClass, paramAccess));
        var wrapperMethod = wrapperBuilder
                .addParameter(flatClass, "request")
                .addException(Exception.class)
                .addStatement("$L(id, $L)", methodName, callArgs)
                .build();

        return List.of(convenienceMethod, wrapperMethod);
    }

    private static CodeBlock polymorphicCallArguments(
            PolymorphicAggregateManifest polymorphic,
            List<ParameterSpec> pathParams,
            CodeBlock request
    ) {
        var arguments = CodeBlock.builder();
        polymorphic.parent().ifPresent(parent -> arguments.add("$N, ", parent.name()));
        pathParams.forEach(parameter -> arguments.add("$N, ", parameter.name()));
        return arguments.add("$L", request).build();
    }

    List<MethodSpec> updateMethodsForPolymorphic(
            PolymorphicAggregateManifest polymorphic,
            AggregateManifest subtype,
            UpdateManifest update,
            PrefabContext context
    ) {
        var leafName = leafName(subtype.simpleName());
        var operationName = uncapitalize(leafName + capitalize(update.operationName()));
        var paths = PathVariables.extractFrom(update.path());
        var keys = update.pathParameters().stream().map(VariableManifest::name).collect(Collectors.toSet());
        var input = new RestOperationInput(update.parameters(), subtype.parent().map(VariableManifest::name),
                keys, paths, context);
        var bodyType = ClassName.get(
                polymorphic.packageName() + (input.needsAdapter() ? ".infrastructure.http" : ".application"),
                "%s%s%sRequest".formatted(leafName, capitalize(update.operationName()),
                        input.needsAdapter() ? "Http" : ""));
        var individualParams = input.body().stream()
                .flatMap(parameter -> context.requestParameterBuilder().buildTestClientParameter(parameter, Frontend.REST).stream())
                .toList();
        var routeParams = paths.stream()
                .map(name -> ParameterSpec.builder(String.class, name).build())
                .toList();
        var requestParts = input.body().stream()
                .flatMap(parameter -> context.requestParameterBuilder()
                        .buildMethodParameter(parameter, Frontend.REST).stream())
                .toList();
        var rawPath = "/" + ControllerUtil.pathOf(polymorphic) + "/{id}" + update.path();
        var path = CodeBlock.builder().add("$S", rawPath);
        polymorphic.parent().ifPresent(parent -> path.add(", $N", parent.name()));
        path.add(", id");
        PathVariables.extractFrom(update.path()).forEach(name -> path.add(", $N", name));

        if (input.body().isEmpty()) {
            return List.of(buildPolymorphicNoBodyMethod(polymorphic, operationName, update, path.build(), routeParams));
        }
        return List.of(
                buildIndividualParamsDelegateMethod(
                        polymorphic, operationName, bodyType, individualParams, routeParams, operationName),
                buildPolymorphicRequestOverload(
                        polymorphic, operationName, bodyType, update, path.build(), routeParams, requestParts));
    }

    private static MethodSpec buildPolymorphicNoBodyMethod(
            PolymorphicAggregateManifest polymorphic,
            String operationName,
            UpdateManifest update,
            CodeBlock path,
            List<ParameterSpec> routeParams
    ) {
        var method = MethodSpec.methodBuilder(operationName)
                .addModifiers(Modifier.PUBLIC)
                .returns(void.class)
                .addParameter(String.class, "id");
        polymorphic.parent().ifPresent(parent -> method.addParameter(String.class, parent.name()));
        method.addParameters(routeParams);
        return method
                .addException(Exception.class)
                .addStatement("""
                                mockMvc.perform($T.$N($L)$L
                                        .contentType($T.APPLICATION_JSON)
                                        )
                                        .andExpect($T.status().isOk())""",
                        MOCK_MVC_REQUEST_BUILDERS,
                        update.method().toLowerCase(),
                        path,
                        ControllerUtil.withMockUser(update.security()),
                        org.springframework.http.MediaType.class,
                        MOCK_MVC_RESULT_MATCHERS)
                .build();
    }

    private static MethodSpec buildIndividualParamsDelegateMethod(
            PolymorphicAggregateManifest polymorphic,
            String methodName,
            ClassName bodyType,
            List<ParameterSpec> individualParams,
            List<ParameterSpec> pathParams,
            String delegateTarget
    ) {
        var method = MethodSpec.methodBuilder(methodName)
                .addModifiers(Modifier.PUBLIC)
                .returns(void.class)
                .addParameter(String.class, "id");
        polymorphic.parent().ifPresent(parent -> method.addParameter(String.class, parent.name()));
        method.addParameters(pathParams);
        var callArgs = CodeBlock.builder();
        polymorphic.parent().ifPresent(parent -> callArgs.add("$N, ", parent.name()));
        pathParams.forEach(parameter -> callArgs.add("$N, ", parameter.name()));
        callArgs.add("new $T($L)", bodyType, TestClientArguments.of(individualParams));
        return method.addParameters(individualParams)
                .addException(Exception.class)
                .addStatement("$L(id, $L)", delegateTarget, callArgs.build())
                .build();
    }

    private static MethodSpec buildPolymorphicRequestOverload(
            PolymorphicAggregateManifest polymorphic,
            String operationName,
            ClassName bodyType,
            UpdateManifest update,
            CodeBlock path,
            List<ParameterSpec> routeParams,
            List<ParameterSpec> requestParts
    ) {
        var method = MethodSpec.methodBuilder(operationName)
                .addModifiers(Modifier.PUBLIC)
                .returns(void.class)
                .addParameter(String.class, "id");
        polymorphic.parent().ifPresent(parent -> method.addParameter(String.class, parent.name()));
        method.addParameters(routeParams);
        method.addParameter(bodyType, "request").addException(Exception.class);
        if (!requestParts.isEmpty()) {
            var files = requestParts.stream()
                    .filter(part -> part.type().equals(ClassName.get(MultipartFile.class)))
                    .map(part -> CodeBlock.of(".file($T.mockMultipartFile($S, request.$N()))",
                            TEST_UTIL, part.name(), part.name()))
                    .collect(CodeBlock.joining(""));
            return method.addStatement("""
                            mockMvc.perform($T.multipart($T.valueOf($S), $L)$L$L
                                .part(new $T($S, null, jsonMapper.writeValueAsBytes(request), $T.APPLICATION_JSON)))
                                .andExpect($T.status().isOk())""",
                            MOCK_MVC_REQUEST_BUILDERS, HttpMethod.class, update.method().toUpperCase(Locale.ROOT),
                            path, ControllerUtil.withMockUser(update.security()), files, MOCK_PART, "body",
                            MediaType.class, MOCK_MVC_RESULT_MATCHERS)
                    .build();
        }
        return method.addStatement("""
                                mockMvc.perform($T.$N($L)$L
                                        .contentType($T.APPLICATION_JSON)
                                        .content(jsonMapper.writeValueAsString(request)))
                                        .andExpect($T.status().isOk())""",
                        MOCK_MVC_REQUEST_BUILDERS,
                        update.method().toLowerCase(),
                        path,
                        ControllerUtil.withMockUser(update.security()),
                        org.springframework.http.MediaType.class,
                        MOCK_MVC_RESULT_MATCHERS)
                .build();
    }

    private static String leafName(String simpleName) {
        var dotIndex = simpleName.lastIndexOf('.');
        return dotIndex >= 0 ? simpleName.substring(dotIndex + 1) : simpleName;
    }

    private static String uniqueName(String candidate, Set<String> occupied) {
        while (occupied.contains(candidate)) {
            candidate += "_";
        }
        return candidate;
    }
}
