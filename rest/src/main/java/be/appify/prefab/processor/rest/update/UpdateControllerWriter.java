package be.appify.prefab.processor.rest.update;

import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.PathVariables;
import be.appify.prefab.processor.rest.RestOperationInput;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static be.appify.prefab.processor.rest.ControllerUtil.addParentPathVariable;
import static be.appify.prefab.processor.rest.ControllerUtil.operationAnnotation;
import static be.appify.prefab.processor.rest.ControllerUtil.pathParameterAnnotation;
import static be.appify.prefab.processor.rest.ControllerUtil.requestMapping;
import static be.appify.prefab.processor.rest.ControllerUtil.responseType;
import static be.appify.prefab.processor.rest.ControllerUtil.scopedArguments;
import static be.appify.prefab.processor.rest.ControllerUtil.securedAnnotation;
import static javax.lang.model.element.Modifier.PUBLIC;
import static org.apache.commons.text.WordUtils.capitalize;

class UpdateControllerWriter {
    MethodSpec updateMethod(AggregateManifest manifest, UpdateManifest update, PrefabContext context) {
        var responseType = responseType(manifest);
        var pathVariables = PathVariables.extractFrom(update.path());
        var keyNames = update.pathParameters().stream().map(VariableManifest::name).collect(Collectors.toSet());
        var input = new RestOperationInput(update.parameters(), manifest.parent().map(VariableManifest::name),
                keyNames, pathVariables, context);
        var requestParts = input.body().stream()
                .flatMap(parameter -> context.requestParameterBuilder().buildMethodParameter(parameter, Frontend.REST).stream())
                .toList();
        var idParameter = ParameterSpec.builder(String.class, "id")
                .addAnnotation(PathVariable.class);
        pathParameterAnnotation("The " + manifest.simpleName() + " ID").ifPresent(idParameter::addAnnotation);
        var method = MethodSpec.methodBuilder(update.operationName())
                .addModifiers(PUBLIC)
                .addAnnotation(requestMapping(update.method(), "/{id}" + update.path(), requestParts))
                .returns(ParameterizedTypeName.get(ClassName.get(ResponseEntity.class), responseType))
                .addParameter(idParameter.build());
        operationAnnotation(capitalize(update.operationName()) + " " + manifest.simpleName()).ifPresent(method::addAnnotation);
        securedAnnotation(update.security()).ifPresent(method::addAnnotation);
        pathVariables.forEach(name -> {
            var paramSpec = ParameterSpec.builder(String.class, name)
                    .addAnnotation(PathVariable.class);
            pathParameterAnnotation("The " + name).ifPresent(paramSpec::addAnnotation);
            method.addParameter(paramSpec.build());
        });
        var sharedType = ClassName.get("%s.application".formatted(manifest.packageName()),
                "%s%sRequest".formatted(manifest.simpleName(), capitalize(update.operationName())));
        if (!input.body().isEmpty()) {
            var bodyType = input.needsAdapter()
                    ? input.writeAdapter(manifest.packageName(),
                            "%s%sHttpRequest".formatted(manifest.simpleName(), capitalize(update.operationName())),
                            manifest.type().asElement())
                    : sharedType;
            method.addParameter(ParameterSpec.builder(bodyType, "request")
                    .addAnnotation(Valid.class)
                    .addAnnotation(requestParts.isEmpty()
                            ? AnnotationSpec.builder(RequestBody.class).build()
                            : AnnotationSpec.builder(RequestPart.class)
                                    .addMember("name", "$S", "body")
                                    .build())
                    .build());
            requestParts.forEach(method::addParameter);
        }
        var parentVariable = addParentPathVariable(method, manifest.parent());
        var arguments = CodeBlock.builder().add("$L", scopedArguments(parentVariable, "id"));
        update.pathParameters().forEach(parameter -> arguments.add(", $L", input.keyValue(parameter.name())));
        if (!update.requestParameters().isEmpty()) {
            var request = input.needsAdapter() ? input.sharedRequest(sharedType) : CodeBlock.of("request");
            arguments.add(", $L$L", request, ControllerUtil.withCalls(requestParts, ""));
        }
        if (update.asyncCommit()) {
            method.addStatement("return service.$N($L).map(it -> $T.accepted().<$T>build()).orElse($T.notFound().build())",
                    update.operationName(), arguments.build(), ResponseEntity.class, responseType, ResponseEntity.class);
        } else {
            method.addStatement("return toResponse(service.$N($L))", update.operationName(), arguments.build());
        }
        return method.build();
    }

    MethodSpec updateDispatchMethodForPolymorphic(
            PolymorphicAggregateManifest polymorphic,
            List<Map.Entry<AggregateManifest, UpdateManifest>> group,
            boolean hasUnexposedSubtypes,
            String methodName,
            ClassName restRequestType,
            PrefabContext context,
            List<ParameterSpec> requestParts,
            boolean multipart
    ) {
        var update = group.getFirst().getValue();
        var operationName = capitalize(update.operationName());
        var responseType = responseType(polymorphic);
        var pathVariables = List.copyOf(PathVariables.extractFrom(update.path()));
        var occupied = new HashSet<>(pathVariables);
        occupied.addAll(List.of("id", "request"));
        polymorphic.parent().map(ControllerUtil::parentPathVariable).ifPresent(occupied::add);
        requestParts.stream().map(ParameterSpec::name).forEach(occupied::add);
        var variantName = uniqueName("r", occupied);

        var switchCases = group.stream()
                .map(e -> buildUpdateDispatchCase(
                        polymorphic, operationName, restRequestType, Set.copyOf(pathVariables), e, context,
                        multipart, variantName))
                .collect(CodeBlock.joining("\n"));
        if (hasUnexposedSubtypes) {
            switchCases = CodeBlock.builder().add(switchCases)
                    .add("\ndefault -> throw new $T($T.NOT_FOUND);", ResponseStatusException.class, HttpStatus.class)
                    .build();
        }

        var idParameter = ParameterSpec.builder(String.class, "id")
                .addAnnotation(PathVariable.class);
        pathParameterAnnotation("The " + polymorphic.simpleName() + " ID").ifPresent(idParameter::addAnnotation);

        var method = MethodSpec.methodBuilder(methodName)
                .addModifiers(PUBLIC)
                .addAnnotation(requestMapping(update.method(), "/{id}" + update.path(),
                        multipart ? requestParts : List.of()))
                .returns(ParameterizedTypeName.get(ClassName.get(ResponseEntity.class), responseType))
                .addParameter(idParameter.build());
        operationAnnotation(capitalize(update.operationName()) + " " + polymorphic.simpleName()).ifPresent(method::addAnnotation);
        securedAnnotation(update.security()).ifPresent(method::addAnnotation);
        addParentPathVariable(method, polymorphic.parent());
        pathVariables.forEach(name -> {
            var pathParam = ParameterSpec.builder(String.class, name).addAnnotation(PathVariable.class);
            pathParameterAnnotation("The " + name).ifPresent(pathParam::addAnnotation);
            method.addParameter(pathParam.build());
        });
        method.addParameter(ParameterSpec.builder(restRequestType, "request")
                .addAnnotation(Valid.class)
                .addAnnotation(multipart
                        ? AnnotationSpec.builder(RequestPart.class).addMember("name", "$S", "body").build()
                        : AnnotationSpec.builder(RequestBody.class).build())
                .build());
        if (multipart) {
            requestParts.forEach(part -> method.addParameter(part.toBuilder()
                    .addAnnotation(AnnotationSpec.builder(RequestPart.class)
                            .addMember("name", "$S", part.name())
                            .addMember("required", "false")
                            .build())
                    .build()));
        }
        if (!multipart && group.stream().allMatch(entry -> !PolymorphicUpdateParts.of(entry, context).isEmpty())) {
            return method.addCode("switch (request) {\n$L\n}\n", switchCases).build();
        }
        method.addStatement("return toResponse(switch (request) {\n$L\n})", switchCases);
        return method.build();
    }

    private static CodeBlock buildUpdateDispatchCase(
            PolymorphicAggregateManifest polymorphic,
            String operationName,
            ClassName restRequestType,
            Set<String> pathVariables,
            Map.Entry<AggregateManifest, UpdateManifest> entry,
            PrefabContext context,
            boolean multipart,
            String variantName
    ) {
        var leafName = leafName(entry.getKey().simpleName());
        var restRequestClass = restRequestType.nestedClass("%s%sRequest".formatted(leafName, operationName));
        var flatClass = ClassName.get(polymorphic.packageName() + ".application",
                "%s%sRequest".formatted(leafName, operationName));
        var serviceMethod = uncapitalize(leafName + operationName);
        var update = entry.getValue();
        var keys = update.pathParameters().stream().map(VariableManifest::name).collect(Collectors.toSet());
        var input = new RestOperationInput(update.parameters(), entry.getKey().parent().map(VariableManifest::name),
                keys, pathVariables, context);
        var parts = PolymorphicUpdateParts.of(entry, context);
        if (!multipart && !parts.isEmpty()) {
            return CodeBlock.of("case $T $N -> throw new $T($T.UNSUPPORTED_MEDIA_TYPE, $S);",
                    restRequestClass, variantName, ResponseStatusException.class, HttpStatus.class,
                    "This request requires multipart file parts.");
        }
        var parentVariable = polymorphic.parent().map(ControllerUtil::parentPathVariable);
        var arguments = CodeBlock.builder().add("$L", scopedArguments(parentVariable, "id"));
        update.pathParameters().forEach(parameter -> arguments.add(", $L", input.keyValue(parameter.name(), variantName)));
        if (!update.requestParameters().isEmpty()) {
            var overrides = multipart ? parts.stream().collect(Collectors.toMap(ParameterSpec::name,
                    part -> CodeBlock.of("$T.toUpload($N)",
                            ClassName.get("be.appify.prefab.core.binary", "BinaryControllerUtil"), part.name())))
                    : Map.<String, CodeBlock>of();
            arguments.add(", $L", input.sharedRequest(flatClass, variantName, overrides));
        }
        var call = CodeBlock.of("service.$L($L)", serviceMethod, arguments.build());
        if (multipart && !parts.isEmpty()) {
            var checks = CodeBlock.builder();
            parts.forEach(part -> checks.add("if ($N == null) throw new $T($T.BAD_REQUEST, $S);\n",
                    part.name(), ResponseStatusException.class, HttpStatus.class,
                    "Missing multipart part: " + part.name()));
            return CodeBlock.of("case $T $N -> {\n$Lyield $L;\n}", restRequestClass, variantName, checks.build(), call);
        }
        return CodeBlock.of("case $T $N -> $L;", restRequestClass, variantName, call);
    }

    MethodSpec updateMethodForPolymorphic(
            PolymorphicAggregateManifest polymorphic,
            AggregateManifest subtype,
            UpdateManifest update,
            PrefabContext context
    ) {
        var leafName = leafName(subtype.simpleName());
        var responseType = responseType(polymorphic);
        var pathVariables = PathVariables.extractFrom(update.path());
        var keys = update.pathParameters().stream().map(VariableManifest::name).collect(Collectors.toSet());
        var input = new RestOperationInput(update.parameters(), subtype.parent().map(VariableManifest::name),
                keys, pathVariables, context);
        var requestParts = input.body().stream()
                .flatMap(parameter -> context.requestParameterBuilder().buildMethodParameter(parameter, Frontend.REST).stream())
                .toList();
        var idParameter = ParameterSpec.builder(String.class, "id")
                .addAnnotation(PathVariable.class);
        pathParameterAnnotation("The " + polymorphic.simpleName() + " ID").ifPresent(idParameter::addAnnotation);
        var operationName = leafName + capitalize(update.operationName());
        var method = MethodSpec.methodBuilder(uncapitalize(operationName))
                .addModifiers(PUBLIC)
                .addAnnotation(requestMapping(update.method(), "/{id}" + update.path(), requestParts))
                .returns(ParameterizedTypeName.get(ClassName.get(ResponseEntity.class), responseType))
                .addParameter(idParameter.build());
        operationAnnotation(capitalize(update.operationName()) + " " + leafName).ifPresent(method::addAnnotation);
        securedAnnotation(update.security()).ifPresent(method::addAnnotation);
        var parentVariable = addParentPathVariable(method, polymorphic.parent());
        pathVariables.forEach(name -> {
            var paramSpec = ParameterSpec.builder(String.class, name)
                    .addAnnotation(PathVariable.class);
            pathParameterAnnotation("The " + name).ifPresent(paramSpec::addAnnotation);
            method.addParameter(paramSpec.build());
        });
        var sharedType = ClassName.get("%s.application".formatted(polymorphic.packageName()),
                "%s%sRequest".formatted(leafName, capitalize(update.operationName())));
        if (!input.body().isEmpty()) {
            var bodyType = input.needsAdapter()
                    ? input.writeAdapter(polymorphic.packageName(),
                            "%s%sHttpRequest".formatted(leafName, capitalize(update.operationName())),
                            subtype.type().asElement())
                    : sharedType;
            method.addParameter(ParameterSpec.builder(bodyType, "request")
                    .addAnnotation(Valid.class)
                    .addAnnotation(requestParts.isEmpty()
                            ? AnnotationSpec.builder(RequestBody.class).build()
                            : AnnotationSpec.builder(RequestPart.class)
                                    .addMember("name", "$S", "body")
                                    .build())
                    .build());
            requestParts.forEach(method::addParameter);
        }
        var arguments = CodeBlock.builder().add("$L", scopedArguments(parentVariable, "id"));
        update.pathParameters().forEach(parameter -> arguments.add(", $L", input.keyValue(parameter.name())));
        if (!update.requestParameters().isEmpty()) {
            var request = input.needsAdapter() ? input.sharedRequest(sharedType) : CodeBlock.of("request");
            arguments.add(", $L$L", request, ControllerUtil.withCalls(requestParts, ""));
        }
        method.addStatement("return toResponse(service.$N($L))", uncapitalize(operationName), arguments.build());
        return method.build();
    }

    private static String leafName(String simpleName) {
        var dotIndex = simpleName.lastIndexOf('.');
        return dotIndex >= 0 ? simpleName.substring(dotIndex + 1) : simpleName;
    }

    private static String uncapitalize(String s) {
        if (s == null || s.isEmpty()) return s;
        return Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }

    private static String uniqueName(String candidate, Set<String> occupied) {
        while (occupied.contains(candidate)) {
            candidate += "_";
        }
        return candidate;
    }
}
