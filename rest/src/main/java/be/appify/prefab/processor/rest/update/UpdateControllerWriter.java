package be.appify.prefab.processor.rest.update;

import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.PathVariables;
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
import java.util.Map;
import java.util.stream.Collectors;

import static be.appify.prefab.processor.rest.ControllerUtil.guardParent;
import static be.appify.prefab.processor.rest.ControllerUtil.operationAnnotation;
import static be.appify.prefab.processor.rest.ControllerUtil.pathParameterAnnotation;
import static be.appify.prefab.processor.rest.ControllerUtil.requestMapping;
import static be.appify.prefab.processor.rest.ControllerUtil.responseType;
import static be.appify.prefab.processor.rest.ControllerUtil.securedAnnotation;
import static javax.lang.model.element.Modifier.PUBLIC;
import static org.apache.commons.text.WordUtils.capitalize;

class UpdateControllerWriter {
    MethodSpec updateMethod(AggregateManifest manifest, UpdateManifest update, PrefabContext context) {
        var responseType = responseType(manifest);
        var requestParts = update.requestParameters().stream()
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
        update.pathParameters().forEach(pathParam -> {
            var paramSpec = ParameterSpec.builder(String.class, pathParam.name())
                    .addAnnotation(PathVariable.class);
            pathParameterAnnotation("The " + pathParam.name()).ifPresent(paramSpec::addAnnotation);
            method.addParameter(paramSpec.build());
        });
        var idAndPathArgs = buildIdAndPathArgs(update);
        if (update.requestParameters().isEmpty()) {
            guardParent(method, manifest.parent());
            if (update.asyncCommit()) {
                method.addStatement("return service.$N($L).map(it -> $T.accepted().<$T>build()).orElse($T.notFound().build())",
                        update.operationName(), idAndPathArgs, ResponseEntity.class, responseType, ResponseEntity.class);
            } else {
                method.addStatement("return toResponse(service.$N($L))", update.operationName(), idAndPathArgs);
            }
        } else {
            method.addParameter(ParameterSpec.builder(
                            ClassName.get("%s.application".formatted(manifest.packageName()),
                                    "%s%sRequest".formatted(manifest.simpleName(), capitalize(update.operationName()))),
                            "request")
                    .addAnnotation(Valid.class)
                    .addAnnotation(requestParts.isEmpty()
                            ? AnnotationSpec.builder(RequestBody.class).build()
                            : AnnotationSpec.builder(RequestPart.class)
                                    .addMember("name", "$S", "body")
                                    .build())
                    .build());
            requestParts.forEach(method::addParameter);
            guardParent(method, manifest.parent());
            var withArgs = ControllerUtil.withCalls(requestParts, "");
            if (update.asyncCommit()) {
                method.addStatement("return service.$N($L, request$L).map(it -> $T.accepted().<$T>build()).orElse($T.notFound().build())",
                        update.operationName(), idAndPathArgs, withArgs, ResponseEntity.class, responseType, ResponseEntity.class);
            } else {
                method.addStatement("return toResponse(service.$N($L, request$L))", update.operationName(),
                        idAndPathArgs, withArgs);
            }
        }
        return method.build();
    }

    private static String buildIdAndPathArgs(UpdateManifest update) {
        var pathArgs = update.pathParameters().stream()
                .map(p -> ", " + p.name())
                .collect(Collectors.joining());
        return "id" + pathArgs;
    }

    MethodSpec updateDispatchMethodForPolymorphic(
            PolymorphicAggregateManifest polymorphic,
            List<Map.Entry<AggregateManifest, UpdateManifest>> group,
            boolean hasUnexposedSubtypes,
            String methodName,
            ClassName restRequestType
    ) {
        var update = group.getFirst().getValue();
        var operationName = capitalize(update.operationName());
        var unionName = "%s%sRequest".formatted(polymorphic.simpleName(), operationName);
        var responseType = responseType(polymorphic);
        var pathVariables = List.copyOf(PathVariables.extractFrom(update.path()));

        var switchCases = group.stream()
                .map(e -> buildUpdateDispatchCase(
                        polymorphic, unionName, operationName, restRequestType, pathVariables, e))
                .collect(CodeBlock.joining(";\n"));
        if (hasUnexposedSubtypes) {
            switchCases = CodeBlock.builder().add(switchCases)
                    .add(";\ndefault -> throw new $T($T.NOT_FOUND)", ResponseStatusException.class, HttpStatus.class)
                    .build();
        }

        var idParameter = ParameterSpec.builder(String.class, "id")
                .addAnnotation(PathVariable.class);
        pathParameterAnnotation("The " + polymorphic.simpleName() + " ID").ifPresent(idParameter::addAnnotation);

        var method = MethodSpec.methodBuilder(methodName)
                .addModifiers(PUBLIC)
                .addAnnotation(requestMapping(update.method(), "/{id}" + update.path(), List.of()))
                .returns(ParameterizedTypeName.get(ClassName.get(ResponseEntity.class), responseType))
                .addParameter(idParameter.build());
        operationAnnotation(capitalize(update.operationName()) + " " + polymorphic.simpleName()).ifPresent(method::addAnnotation);
        securedAnnotation(update.security()).ifPresent(method::addAnnotation);
        guardParent(method, polymorphic.parent());
        pathVariables.forEach(name -> {
            var pathParam = ParameterSpec.builder(String.class, name).addAnnotation(PathVariable.class);
            pathParameterAnnotation("The " + name).ifPresent(pathParam::addAnnotation);
            method.addParameter(pathParam.build());
        });
        method.addParameter(ParameterSpec.builder(restRequestType, "request")
                .addAnnotation(Valid.class)
                .addAnnotation(AnnotationSpec.builder(RequestBody.class).build())
                .build());
        method.addStatement("return toResponse(switch (request) {\n$L;\n})", switchCases);
        return method.build();
    }

    private static CodeBlock buildUpdateDispatchCase(
            PolymorphicAggregateManifest polymorphic,
            String unionName,
            String operationName,
            ClassName restRequestType,
            List<String> pathVariables,
            Map.Entry<AggregateManifest, UpdateManifest> entry
    ) {
        var leafName = leafName(entry.getKey().simpleName());
        var restRequestClass = restRequestType.nestedClass("%s%sRequest".formatted(leafName, operationName));
        var flatClass = ClassName.get(polymorphic.packageName() + ".application",
                "%s%sRequest".formatted(leafName, operationName));
        var serviceMethod = uncapitalize(leafName + operationName);
        var pathArgs = entry.getValue().pathParameters().stream()
                .map(parameter -> parameter.name())
                .filter(pathVariables::contains)
                .collect(Collectors.joining(", "));
        var serviceArgs = pathArgs.isEmpty() ? "id" : "id, " + pathArgs;
        if (entry.getValue().requestParameters().isEmpty()) {
            return CodeBlock.of("case $T r -> service.$L(" + serviceArgs + ")", restRequestClass, serviceMethod);
        }
        var paramNames = entry.getValue().requestParameters().stream()
                .map(p -> "r." + p.name() + "()")
                .collect(Collectors.joining(", "));
        return CodeBlock.of("case $T r -> service.$L(" + serviceArgs + ", new $T($L))",
                restRequestClass, serviceMethod, flatClass, paramNames);
    }

    MethodSpec updateMethodForPolymorphic(
            PolymorphicAggregateManifest polymorphic,
            AggregateManifest subtype,
            UpdateManifest update,
            PrefabContext context
    ) {
        var leafName = leafName(subtype.simpleName());
        var responseType = responseType(polymorphic);
        var requestParts = update.requestParameters().stream()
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
        guardParent(method, polymorphic.parent());
        PathVariables.extractFrom(update.path()).forEach(name -> {
            var paramSpec = ParameterSpec.builder(String.class, name)
                    .addAnnotation(PathVariable.class);
            pathParameterAnnotation("The " + name).ifPresent(paramSpec::addAnnotation);
            method.addParameter(paramSpec.build());
        });
        var idAndPathArgs = buildIdAndPathArgs(update);
        if (update.requestParameters().isEmpty()) {
            method.addStatement("return toResponse(service.$N($L))", uncapitalize(operationName), idAndPathArgs);
        } else {
            method.addParameter(ParameterSpec.builder(
                            ClassName.get("%s.application".formatted(polymorphic.packageName()),
                                    "%s%sRequest".formatted(leafName, capitalize(update.operationName()))),
                            "request")
                    .addAnnotation(Valid.class)
                    .addAnnotation(requestParts.isEmpty()
                            ? AnnotationSpec.builder(RequestBody.class).build()
                            : AnnotationSpec.builder(RequestPart.class)
                                    .addMember("name", "$S", "body")
                                    .build())
                    .build());
            requestParts.forEach(method::addParameter);
            method.addStatement("return toResponse(service.$N($L, request$L))", uncapitalize(operationName),
                    idAndPathArgs, ControllerUtil.withCalls(requestParts, ""));
        }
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
}
