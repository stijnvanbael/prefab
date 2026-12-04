package be.appify.prefab.processor.rest.delete;

import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import java.util.Optional;
import javax.lang.model.element.Element;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;

import static be.appify.prefab.processor.rest.ControllerUtil.BELONGS_TO_PARENT;
import static be.appify.prefab.processor.rest.ControllerUtil.operationAnnotation;
import static be.appify.prefab.processor.rest.ControllerUtil.pathParameterAnnotation;
import static be.appify.prefab.processor.rest.ControllerUtil.requestMapping;
import static be.appify.prefab.processor.rest.ControllerUtil.securedAnnotation;
import static javax.lang.model.element.Modifier.PUBLIC;

class DeleteControllerWriter {
    MethodSpec deleteMethod(AggregateOperations aggregate, Operation.Delete operation) {
        return createDeleteMethod(
                aggregate.simpleName(),
                aggregate.parent().map(parent -> new ParentBinding(parent.pathVariable(), parent.type().simpleName())),
                operation.source().getAnnotation(Delete.class),
                operation.source());
    }

    MethodSpec deleteMethod(ClassManifest manifest, Delete delete, Element source) {
        return buildDeleteMethod(manifest.simpleName(), manifest.parent(), delete, source);
    }

    MethodSpec deleteMethodForPolymorphic(PolymorphicAggregateManifest manifest, Delete delete) {
        return buildDeleteMethod(manifest.simpleName(), manifest.parent(), delete, manifest.type().asElement());
    }

    private MethodSpec buildDeleteMethod(
            String aggregateName,
            Optional<VariableManifest> parent,
            Delete delete,
            Element source
    ) {
        return createDeleteMethod(
                aggregateName,
                parent.map(value -> new ParentBinding(
                        ControllerUtil.parentPathVariable(value),
                        value.type().parameters().isEmpty()
                                ? value.type().simpleName()
                                : value.type().parameters().getFirst().simpleName())),
                delete,
                source);
    }

    private MethodSpec createDeleteMethod(
            String aggregateName,
            Optional<ParentBinding> parent,
            Delete delete,
            Element source
    ) {
        var endpoint = RestEndpointSettings.resolve(source, Delete.class);
        var idParameter = ParameterSpec.builder(String.class, "id")
                .addAnnotation(PathVariable.class);
        pathParameterAnnotation("The " + aggregateName + " ID").ifPresent(idParameter::addAnnotation);
        var method = MethodSpec.methodBuilder("delete")
                .addModifiers(PUBLIC)
                .addAnnotation(requestMapping(endpoint.method(), endpoint.path()));
        operationAnnotation("Delete " + aggregateName).ifPresent(method::addAnnotation);
        securedAnnotation(delete.security()).ifPresent(method::addAnnotation);
        method.returns(ParameterizedTypeName.get(ResponseEntity.class, Void.class))
                .addParameter(idParameter.build());
        parent.ifPresent(binding -> {
            var parameter = ParameterSpec.builder(String.class, binding.pathVariable())
                    .addAnnotation(PathVariable.class);
            pathParameterAnnotation("The " + binding.typeName() + " ID").ifPresent(parameter::addAnnotation);
            method.addParameter(parameter.build());
            method.beginControlFlow("if (!service.$N($N, id))", BELONGS_TO_PARENT, binding.pathVariable())
                    .addStatement("return $T.notFound().build()", ResponseEntity.class)
                    .endControlFlow();
        });
        return method
                .addStatement("service.delete(id)")
                .addStatement("return $T.noContent().build()", ResponseEntity.class)
                .build();
    }

    private record ParentBinding(String pathVariable, String typeName) {
    }
}
