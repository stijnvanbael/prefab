package be.appify.prefab.processor.rest.getbyid;

import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;

import static be.appify.prefab.processor.rest.ControllerUtil.addParentPathVariable;
import static be.appify.prefab.processor.rest.ControllerUtil.addParentPathVariableFromOperations;
import static be.appify.prefab.processor.rest.ControllerUtil.operationAnnotation;
import static be.appify.prefab.processor.rest.ControllerUtil.pathParameterAnnotation;
import static be.appify.prefab.processor.rest.ControllerUtil.requestMapping;
import static be.appify.prefab.processor.rest.ControllerUtil.responseType;
import static be.appify.prefab.processor.rest.ControllerUtil.scopedArguments;
import static be.appify.prefab.processor.rest.ControllerUtil.securedAnnotation;
import static javax.lang.model.element.Modifier.PUBLIC;

/** Writes REST controller methods for aggregate lookups. */
public class GetByIdControllerWriter {
    /** Writes the lookup method from the frontend-neutral aggregate and operation descriptors. */
    public MethodSpec getByIdMethod(AggregateOperations aggregate, Operation.GetById operation) {
        var getById = operation.source().getAnnotation(GetById.class);
        var endpoint = RestEndpointSettings.resolve(operation.source(), GetById.class);
        var method = MethodSpec.methodBuilder("getById")
                .addModifiers(PUBLIC)
                .addAnnotation(requestMapping(endpoint.method(), endpoint.path()));
        operationAnnotation("Get " + aggregate.simpleName() + " by ID").ifPresent(method::addAnnotation);
        securedAnnotation(getById.security()).ifPresent(method::addAnnotation);
        var idParameter = ParameterSpec.builder(String.class, "id")
                .addAnnotation(PathVariable.class);
        pathParameterAnnotation("The " + aggregate.simpleName() + " ID").ifPresent(idParameter::addAnnotation);
        method.returns(ParameterizedTypeName.get(
                        ClassName.get(ResponseEntity.class),
                        responseTypeFor(aggregate)))
                .addParameter(idParameter.build());
        var parentVariable = addParentPathVariableFromOperations(method, aggregate.parent());
        return method.addStatement("return toResponse(service.getById($L))", scopedArguments(parentVariable, "id"))
                .build();
    }

    /** Writes the lookup method for a regular aggregate. */
    public MethodSpec getByIdMethod(ClassManifest manifest, GetById getById) {
        var endpoint = RestEndpointSettings.resolve(manifest.element(), GetById.class);
        var method = MethodSpec.methodBuilder("getById")
                .addModifiers(PUBLIC)
                .addAnnotation(requestMapping(endpoint.method(), endpoint.path()));
        operationAnnotation("Get " + manifest.simpleName() + " by ID").ifPresent(method::addAnnotation);
        securedAnnotation(getById.security()).ifPresent(method::addAnnotation);
        var idParameter = ParameterSpec.builder(String.class, "id")
                .addAnnotation(PathVariable.class);
        pathParameterAnnotation("The " + manifest.simpleName() + " ID").ifPresent(idParameter::addAnnotation);
        method.returns(ParameterizedTypeName.get(ClassName.get(ResponseEntity.class),
                        responseType(manifest)))
                .addParameter(idParameter.build());
        var parentVariable = addParentPathVariable(method, manifest.parent());
        return method
                .addStatement("return toResponse(service.getById($L))", scopedArguments(parentVariable, "id"))
                .build();
    }

    /** Writes the lookup method for a polymorphic aggregate. */
    public MethodSpec getByIdMethod(PolymorphicAggregateManifest manifest, GetById getById) {
        var endpoint = RestEndpointSettings.resolve(
                manifest.type().asElement(), GetById.class);
        var method = MethodSpec.methodBuilder("getById")
                .addModifiers(PUBLIC)
                .addAnnotation(requestMapping(endpoint.method(), endpoint.path()));
        operationAnnotation("Get " + manifest.simpleName() + " by ID").ifPresent(method::addAnnotation);
        securedAnnotation(getById.security()).ifPresent(method::addAnnotation);
        var idParameter = ParameterSpec.builder(String.class, "id")
                .addAnnotation(PathVariable.class);
        pathParameterAnnotation("The " + manifest.simpleName() + " ID").ifPresent(idParameter::addAnnotation);
        method.returns(ParameterizedTypeName.get(ClassName.get(ResponseEntity.class),
                        responseType(manifest)))
                .addParameter(idParameter.build());
        var parentVariable = addParentPathVariable(method, manifest.parent());
        return method
                .addStatement("return toResponse(service.getById($L))", scopedArguments(parentVariable, "id"))
                .build();
    }

    private static ClassName responseTypeFor(AggregateOperations aggregate) {
        return ClassName.get("%s.infrastructure.http".formatted(aggregate.packageName()),
                "%sResponse".formatted(aggregate.simpleName()));
    }
}
