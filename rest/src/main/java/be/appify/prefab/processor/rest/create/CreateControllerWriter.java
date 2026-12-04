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
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import javax.lang.model.element.ExecutableElement;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.server.ResponseStatusException;

import static be.appify.prefab.processor.rest.ControllerUtil.operationAnnotation;
import static be.appify.prefab.processor.rest.ControllerUtil.requestMapping;
import static be.appify.prefab.processor.rest.ControllerUtil.securedAnnotation;
import static javax.lang.model.element.Modifier.PUBLIC;

class CreateControllerWriter {
    MethodSpec createMethod(AggregateManifest manifest, ExecutableElement constructor, PrefabContext context) {
        var create = constructor.getAnnotation(Create.class);
        var subtypeName = manifest.simpleName();
        return buildCreateMethod("create", manifest, subtypeName, manifest.packageName(), manifest.simpleName(),
                ControllerUtil.locationPrefix(manifest.parent(), manifest.plural()), constructor, create, context);
    }

    MethodSpec createDispatchMethodForPolymorphic(
            PolymorphicAggregateManifest polymorphic,
            List<Map.Entry<AggregateManifest, ExecutableElement>> group,
            boolean hasUnexposedSubtypes,
            String methodName,
            ClassName restRequestType,
            PrefabContext context,
            List<ParameterSpec> requestParts,
            boolean multipart
    ) {
        var create = group.getFirst().getValue().getAnnotation(Create.class);
        var endpoint = RestEndpointSettings.resolve(group.getFirst().getValue(), Create.class);
        var unionName = "Create%sRequest".formatted(polymorphic.simpleName());
        var redirectPath = ControllerUtil.locationPrefix(polymorphic.parent(), polymorphic.plural());
        var parentName = polymorphic.parent()
                .filter(p -> !p.type().parameters().isEmpty())
                .map(VariableManifest::name);
        var pathVariables = PathVariables.extractFrom(endpoint.path());
        var occupiedNames = new HashSet<>(pathVariables);
        polymorphic.parent().map(ControllerUtil::parentPathVariable).ifPresent(occupiedNames::add);
        occupiedNames.add("request");
        requestParts.stream().map(ParameterSpec::name).forEach(occupiedNames::add);
        var variantName = uniqueName("r", occupiedNames);
        var idName = uniqueName("id", occupiedNames);

        var switchCases = group.stream()
                .map(e -> buildDispatchCase(polymorphic, unionName, restRequestType, e, parentName, pathVariables,
                        context, multipart, variantName))
                .collect(CodeBlock.joining("\n"));
        if (hasUnexposedSubtypes) {
            switchCases = CodeBlock.builder().add(switchCases)
                    .add("\ndefault -> throw new $T($T.NOT_FOUND);", ResponseStatusException.class, HttpStatus.class)
                    .build();
        }

        var method = MethodSpec.methodBuilder(methodName)
                .addModifiers(PUBLIC)
                .addAnnotation(requestMapping(endpoint.method(), endpoint.path(), multipart ? requestParts : List.of()))
                .returns(ParameterizedTypeName.get(ResponseEntity.class, Void.class));
        operationAnnotation("Create a new " + polymorphic.simpleName()).ifPresent(method::addAnnotation);
        securedAnnotation(create.security()).ifPresent(method::addAnnotation);
        parentName.ifPresent(name -> {
            var parentParam = polymorphic.parent().orElseThrow();
            var aggregateTypeName = parentParam.type().parameters().getFirst().simpleName();
            var pathVarSpec = ParameterSpec.builder(String.class, ControllerUtil.parentPathVariable(parentParam))
                    .addAnnotation(PathVariable.class);
            ControllerUtil.pathParameterAnnotation("The " + aggregateTypeName + " ID")
                    .ifPresent(pathVarSpec::addAnnotation);
            method.addParameter(pathVarSpec.build());
        });
        pathVariables.forEach(name -> {
            var pathParam = ParameterSpec.builder(String.class, name).addAnnotation(PathVariable.class);
            ControllerUtil.pathParameterAnnotation("The " + name).ifPresent(pathParam::addAnnotation);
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
        if (!multipart && group.stream().allMatch(entry -> !PolymorphicCreateParts.of(entry, context).isEmpty())) {
            return method.addCode("switch (request) {\n$L\n}\n", switchCases).build();
        }
        method.addStatement("var $N = switch (request) {\n$L\n}", idName, switchCases);
        method.addStatement("return $T.created($T.create($L + $N)).build()",
                ResponseEntity.class, URI.class, redirectPath, idName);
        return method.build();
    }

    private static CodeBlock buildDispatchCase(
            PolymorphicAggregateManifest polymorphic,
            String unionName,
            ClassName restRequestType,
            Map.Entry<AggregateManifest, ExecutableElement> entry,
            Optional<String> parentName,
            Set<String> pathVariables,
            PrefabContext context,
            boolean multipart,
            String variantName
    ) {
        var leafName = leafName(entry.getKey().simpleName());
        var requestClass = ClassName.get(polymorphic.packageName() + ".application", unionName,
                "Create%sRequest".formatted(leafName));
        var restRequestClass = restRequestType.nestedClass("Create%sRequest".formatted(leafName));
        var subtypeParent = CreateServiceWriter.parentFieldName(entry.getKey())
                .filter(name -> entry.getValue().getParameters().stream()
                        .anyMatch(parameter -> parameter.getSimpleName().contentEquals(name)));
        var params = entry.getValue().getParameters().stream()
                .map(parameter -> VariableManifest.of(parameter, context.processingEnvironment())).toList();
        var keys = ServiceKeys.names(entry.getValue());
        var input = new RestOperationInput(params, subtypeParent, keys, pathVariables, context);
        var variantParts = PolymorphicCreateParts.of(entry, context);
        if (!multipart && !variantParts.isEmpty()) {
            return CodeBlock.of("case $T $N -> throw new $T($T.UNSUPPORTED_MEDIA_TYPE, $S);",
                    restRequestClass, variantName, ResponseStatusException.class, HttpStatus.class,
                    "This request requires multipart file parts.");
        }
        var parentArgument = subtypeParent.flatMap(name -> parentName
                        .map(pn -> polymorphic.parent().map(ControllerUtil::parentPathVariable)
                                .orElse(pn + "Id")))
                .orElse("");
        var arguments = new ArrayList<CodeBlock>();
        if (!parentArgument.isEmpty()) {
            arguments.add(CodeBlock.of("$L", parentArgument));
        }
        params.stream().map(VariableManifest::name).filter(keys::contains)
                .map(name -> input.keyValue(name, variantName)).forEach(arguments::add);
        if (!input.sharedBody().isEmpty()) {
            var overrides = multipart ? variantParts.stream().collect(Collectors.toMap(ParameterSpec::name,
                    part -> CodeBlock.of("$T.toUpload($N)",
                            ClassName.get("be.appify.prefab.core.binary", "BinaryControllerUtil"), part.name())))
                    : Map.<String, CodeBlock>of();
            arguments.add(input.sharedRequest(requestClass, variantName, overrides));
        }
        var call = CodeBlock.of("service.create$L($L)", leafName,
                arguments.stream().collect(CodeBlock.joining(", ")));
        if (multipart && !variantParts.isEmpty()) {
            var checks = CodeBlock.builder();
            variantParts.forEach(part -> checks.add("if ($N == null) throw new $T($T.BAD_REQUEST, $S);\n",
                    part.name(), ResponseStatusException.class, HttpStatus.class,
                    "Missing multipart part: " + part.name()));
            return CodeBlock.of("case $T $N -> {\n$Lyield $L;\n}", restRequestClass, variantName, checks.build(), call);
        }
        return CodeBlock.of("case $T $N -> $L;", restRequestClass, variantName, call);
    }

    MethodSpec createMethodForPolymorphic(
            PolymorphicAggregateManifest polymorphic,
            AggregateManifest subtype,
            ExecutableElement constructor,
            PrefabContext context
    ) {
        var create = constructor.getAnnotation(Create.class);
        var leafName = leafName(subtype.simpleName());
        var methodName = "create" + leafName;
        var redirectPath = ControllerUtil.locationPrefix(subtype.parent().or(polymorphic::parent),
                polymorphic.plural());
        return buildCreateMethod(methodName, subtype, leafName, subtype.packageName(), leafName,
                redirectPath, constructor, create, context);
    }

    private MethodSpec buildCreateMethod(
            String methodName,
            AggregateManifest manifest,
            String operationLabel,
            String packageName,
            String requestRecordPrefix,
            CodeBlock redirectBasePath,
            ExecutableElement constructor,
            Create create,
            PrefabContext context
    ) {
        var endpoint = RestEndpointSettings.resolve(constructor, Create.class);
        var pathVarNames = PathVariables.extractFrom(endpoint.path());
        var parentName = CreateServiceWriter.parentFieldName(manifest);
        var params = constructor.getParameters().stream()
                .map(p -> VariableManifest.of(p, context.processingEnvironment()))
                .toList();
        var keyNames = ServiceKeys.names(constructor);
        var input = new RestOperationInput(params, parentName, keyNames, pathVarNames, context);
        var requestParts = input.body().stream()
                .flatMap(parameter -> context.requestParameterBuilder()
                        .buildMethodParameter(parameter, Frontend.REST).stream()).toList();
        var method = MethodSpec.methodBuilder(methodName)
                .addModifiers(PUBLIC)
                .addAnnotation(requestMapping(endpoint.method(), endpoint.path(), requestParts))
                .returns(ParameterizedTypeName.get(ResponseEntity.class, Void.class));
        operationAnnotation("Create a new " + operationLabel).ifPresent(method::addAnnotation);
        securedAnnotation(create.security()).ifPresent(method::addAnnotation);
        if (constructor.getParameters().isEmpty()) {
            method.addStatement("var id = service.$N()", methodName);
        } else {
            parentName.ifPresent(name -> {
                var parentParam = params.stream().filter(p -> name.equals(p.name())).findFirst().orElseThrow();
                var aggregateTypeName = parentParam.type().parameters().isEmpty()
                        ? parentParam.type().simpleName()
                        : parentParam.type().parameters().getFirst().simpleName();
                var pathVarSpec = ParameterSpec.builder(String.class, ControllerUtil.parentPathVariable(parentParam))
                        .addAnnotation(PathVariable.class);
                ControllerUtil.pathParameterAnnotation("The " + aggregateTypeName + " ID")
                        .ifPresent(pathVarSpec::addAnnotation);
                method.addParameter(pathVarSpec.build());
            });
            AsyncCreateControllerWriter.addParameters(pathVarNames, params, method);
            var sharedType = ClassName.get("%s.application".formatted(packageName),
                    "Create%sRequest".formatted(requestRecordPrefix));
            if (!input.body().isEmpty()) {
                var bodyType = input.needsAdapter()
                        ? input.writeAdapter(packageName, "Create%sHttpRequest".formatted(requestRecordPrefix),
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
            var serviceArgs = buildServiceArgs(parentName, params, requestParts, keyNames, input, sharedType);
            method.addStatement("var id = service.$N($L)", methodName, serviceArgs);
        }
        return method
                .addStatement("return $T.created($T.create($L + id)).build()",
                        ResponseEntity.class, URI.class, redirectBasePath)
                .build();
    }

    private static CodeBlock buildServiceArgs(
            Optional<String> parentName,
            List<VariableManifest> params,
            List<ParameterSpec> requestParts,
            Set<String> keyNames,
            RestOperationInput input,
            ClassName sharedType
    ) {
        var parentArg = parentName.map(name -> params.stream()
                .filter(p -> name.equals(p.name())).findFirst().orElseThrow())
                .map(ControllerUtil::parentPathVariable)
                .orElse("");
        var keyArgs = params.stream()
                .map(VariableManifest::name)
                .filter(keyNames::contains)
                .map(input::keyValue)
                .toList();
        var args = new ArrayList<CodeBlock>();
        if (!parentArg.isEmpty()) {
            args.add(CodeBlock.of("$L", parentArg));
        }
        args.addAll(keyArgs);
        if (!input.sharedBody().isEmpty()) {
            var request = input.needsAdapter() ? input.sharedRequest(sharedType) : CodeBlock.of("request");
            args.add(CodeBlock.of("$L$L", request, ControllerUtil.withCalls(requestParts, "")));
        }
        return args.stream().collect(CodeBlock.joining(", "));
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
