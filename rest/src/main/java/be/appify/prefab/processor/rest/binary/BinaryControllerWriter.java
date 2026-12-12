package be.appify.prefab.processor.rest.binary;

import be.appify.prefab.core.annotations.operation.Download;
import be.appify.prefab.processor.AnnotationManifest;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseBody;

import javax.lang.model.element.Modifier;

import static be.appify.prefab.processor.rest.ControllerUtil.addParentPathVariable;
import static be.appify.prefab.processor.rest.ControllerUtil.addParentPathVariableFromOperations;
import static be.appify.prefab.processor.rest.ControllerUtil.operationAnnotation;
import static be.appify.prefab.processor.rest.ControllerUtil.pathParameterAnnotation;
import static be.appify.prefab.processor.rest.ControllerUtil.requestMapping;
import static be.appify.prefab.processor.rest.ControllerUtil.scopedArguments;
import static be.appify.prefab.processor.rest.ControllerUtil.securedAnnotation;
import static org.apache.commons.lang3.StringUtils.capitalize;

class BinaryControllerWriter {
    MethodSpec downloadMethod(AggregateOperations aggregate, Operation.Download operation) {
        var field = operation.source().getAnnotation(Download.class);
        var endpoint = RestEndpointSettings.resolve(
                operation.source(), Download.class, "GET", "/{id}/" + operation.field());
        var idParameter = ParameterSpec.builder(String.class, "id")
                .addAnnotation(PathVariable.class);
        pathParameterAnnotation("The " + aggregate.simpleName() + " ID").ifPresent(idParameter::addAnnotation);
        var method = MethodSpec.methodBuilder("download%s".formatted(capitalize(operation.field())))
                .addModifiers(Modifier.PUBLIC)
                .returns(ParameterizedTypeName.get(ResponseEntity.class, InputStreamResource.class))
                .addAnnotation(requestMapping(endpoint.method(), endpoint.path()))
                .addAnnotation(ResponseBody.class);
        operationAnnotation("Download " + capitalize(operation.field()) + " for " + aggregate.simpleName())
                .ifPresent(method::addAnnotation);
        securedAnnotation(field.security()).ifPresent(method::addAnnotation);
        method.addParameter(idParameter.build());
        var parentVariable = addParentPathVariableFromOperations(method, aggregate.parent());
        return method
                .addStatement("""
                                return service.getById($L)
                                .map($T::$N)
                                .map($T::toResponseEntity)
                                .orElse($T.notFound().build())""",
                        scopedArguments(parentVariable, "id"),
                        aggregate.aggregate(),
                        operation.field(),
                        ClassName.get("be.appify.prefab.core.binary", "BinaryControllerUtil"),
                        ResponseEntity.class)
                .build();
    }

    MethodSpec downloadMethod(ClassManifest manifest, VariableManifest field) {
        var endpoint = RestEndpointSettings.resolve(field.element(), Download.class, "GET", "/{id}/" + field.name());
        var idParameter = ParameterSpec.builder(String.class, "id")
                .addAnnotation(PathVariable.class);
        pathParameterAnnotation("The " + manifest.simpleName() + " ID").ifPresent(idParameter::addAnnotation);
        var method = MethodSpec.methodBuilder("download%s".formatted(capitalize(field.name())))
                .addModifiers(Modifier.PUBLIC)
                .returns(ParameterizedTypeName.get(ResponseEntity.class, InputStreamResource.class))
                .addAnnotation(requestMapping(endpoint.method(), endpoint.path()))
                .addAnnotation(ResponseBody.class);
        operationAnnotation("Download " + capitalize(field.name()) + " for " + manifest.simpleName()).ifPresent(method::addAnnotation);
        var security = field.getAnnotation(Download.class).map(AnnotationManifest::value).orElseThrow().security();
        securedAnnotation(security).ifPresent(method::addAnnotation);
        method.addParameter(idParameter.build());
        var parentVariable = addParentPathVariable(method, manifest.parent());
        return method
                .addStatement("""
                                return service.getById($L)
                                .map($T::$N)
                                .map($T::toResponseEntity)
                                .orElse($T.notFound().build())""",
                        scopedArguments(parentVariable, "id"),
                        manifest.className(),
                        field.name(),
                        ClassName.get("be.appify.prefab.core.binary", "BinaryControllerUtil"),
                        ResponseEntity.class)
                .build();
    }
}
