package be.appify.prefab.processor.rest.create;

import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.processor.AggregateManifest;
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

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.lang.model.element.ExecutableElement;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;

import static be.appify.prefab.processor.rest.ControllerUtil.operationAnnotation;
import static be.appify.prefab.processor.rest.ControllerUtil.requestMapping;
import static be.appify.prefab.processor.rest.ControllerUtil.securedAnnotation;
import static javax.lang.model.element.Modifier.PUBLIC;
import static org.apache.commons.text.WordUtils.capitalize;

/**
 * Generates the controller method for an async-commit {@code @Create} static factory.
 *
 * <p>The method delegates to the service and returns {@code 202 Accepted} with no body,
 * because the aggregate is not yet persisted at this point.
 */
class AsyncCreateControllerWriter {

    MethodSpec createMethod(AggregateManifest manifest, ExecutableElement factoryMethod, PrefabContext context) {
        var create = factoryMethod.getAnnotation(Create.class);
        var endpoint = RestEndpointSettings.resolve(factoryMethod, Create.class);
        var pathVarNames = PathVariables.extractFrom(endpoint.path());
        var params = factoryMethod.getParameters().stream()
                .map(p -> VariableManifest.of(p, context.processingEnvironment()))
                .toList();
        var parentName = CreateServiceWriter.parentFieldName(manifest);
        var keyNames = ServiceKeys.names(factoryMethod);
        var input = new RestOperationInput(params, parentName, keyNames, pathVarNames, context);
        var requestParts = input.body().stream()
                .flatMap(p -> context.requestParameterBuilder().buildMethodParameter(p, Frontend.REST).stream())
                .toList();
        var operationName = factoryMethod.getSimpleName().toString();
        var method = MethodSpec.methodBuilder(operationName)
                .addModifiers(PUBLIC)
                .addAnnotation(requestMapping(endpoint.method(), endpoint.path(), requestParts))
                .returns(ParameterizedTypeName.get(ResponseEntity.class, Void.class));
        operationAnnotation(capitalize(operationName) + " " + manifest.simpleName() + " (async)").ifPresent(method::addAnnotation);
        securedAnnotation(create.security()).ifPresent(method::addAnnotation);
        parentName.ifPresent(name -> {
            var parentParam = manifest.parent().orElseThrow();
            var aggregateTypeName = parentParam.type().parameters().getFirst().simpleName();
            var pathVarSpec = ParameterSpec.builder(String.class, ControllerUtil.parentPathVariable(parentParam))
                    .addAnnotation(PathVariable.class);
            ControllerUtil.pathParameterAnnotation("The " + aggregateTypeName + " ID")
                    .ifPresent(pathVarSpec::addAnnotation);
            method.addParameter(pathVarSpec.build());
        });
        addParameters(pathVarNames, params, method);
        var requestRecordName = capitalize(operationName) + "Request";
        var sharedType = ClassName.get(manifest.packageName() + ".application", requestRecordName);
        if (!input.body().isEmpty()) {
            var bodyType = input.needsAdapter()
                    ? input.writeAdapter(manifest.packageName(), capitalize(operationName) + "HttpRequest",
                            manifest.type().asElement())
                    : sharedType;
            method.addParameter(ParameterSpec.builder(bodyType, "request")
                    .addAnnotation(Valid.class)
                    .addAnnotation(requestParts.isEmpty()
                            ? AnnotationSpec.builder(RequestBody.class).build()
                            : AnnotationSpec.builder(RequestPart.class).addMember("name", "$S", "body").build())
                    .build());
            requestParts.forEach(method::addParameter);
        }
        var arguments = new java.util.ArrayList<CodeBlock>();
        manifest.parent().filter(p -> parentName.isPresent()).map(ControllerUtil::parentPathVariable)
                .ifPresent(name -> arguments.add(CodeBlock.of("$N", name)));
        params.stream().map(VariableManifest::name).filter(keyNames::contains)
                .map(input::keyValue).forEach(arguments::add);
        if (!input.sharedBody().isEmpty()) {
            var request = input.needsAdapter() ? input.sharedRequest(sharedType) : CodeBlock.of("request");
            arguments.add(CodeBlock.of("$L$L", request, ControllerUtil.withCalls(requestParts, "")));
        }
        method.addStatement("service.$N($L)", operationName, arguments.stream().collect(CodeBlock.joining(", ")));
        method.addStatement("return $T.accepted().build()", ResponseEntity.class);
        return method.build();
    }

    static void addParameters(Set<String> pathVarNames, List<VariableManifest> params, MethodSpec.Builder method) {
        params.stream()
                .filter(p -> pathVarNames.contains(p.name()))
                .forEach(p -> {
                    var spec = ParameterSpec.builder(String.class, p.name())
                            .addAnnotation(PathVariable.class);
                    ControllerUtil.pathParameterAnnotation("The " + p.name()).ifPresent(spec::addAnnotation);
                    method.addParameter(spec.build());
                });
    }
}
