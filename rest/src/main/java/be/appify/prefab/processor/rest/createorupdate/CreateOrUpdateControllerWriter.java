package be.appify.prefab.processor.rest.createorupdate;

import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.operation.CreateOrUpdateBinding;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.PathVariables;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import be.appify.prefab.processor.rest.create.CreateServiceWriter;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.HashSet;
import java.util.stream.Collectors;
import javax.lang.model.element.Modifier;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;

import static be.appify.prefab.processor.rest.ControllerUtil.operationAnnotation;
import static be.appify.prefab.processor.rest.ControllerUtil.requestMapping;
import static be.appify.prefab.processor.rest.ControllerUtil.securedAnnotation;

class CreateOrUpdateControllerWriter {

    MethodSpec createOrUpdateMethod(AggregateManifest manifest, CreateOrUpdateManifest createOrUpdate, PrefabContext context) {
        var create = createOrUpdate.createConstructor().getAnnotation(Create.class);
        var endpoint = RestEndpointSettings.resolve(createOrUpdate.createConstructor(), Create.class);
        var pathVarNames = new HashSet<>(PathVariables.extractFrom(endpoint.path()));
        var lookupVar = createOrUpdate.lookupVariable();
        pathVarNames.add(lookupVar);
        var redirectPath = ControllerUtil.locationPrefix(manifest.parent(), manifest.plural());

        var params = createOrUpdate.createConstructor().getParameters().stream()
                .map(p -> VariableManifest.of(p, context.processingEnvironment()))
                .toList();
        var parentName = CreateServiceWriter.parentFieldName(manifest);
        var bodyParams = params.stream()
                .filter(p -> !pathVarNames.contains(p.name()))
                .filter(p -> parentName.map(name -> !name.equals(p.name())).orElse(true))
                .toList();

        var method = MethodSpec.methodBuilder("create")
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(requestMapping(endpoint.method(), endpoint.path(), java.util.List.of()))
                .returns(ParameterizedTypeName.get(ResponseEntity.class, Void.class));

        operationAnnotation("Create or update " + manifest.simpleName()).ifPresent(method::addAnnotation);
        securedAnnotation(create.security()).ifPresent(method::addAnnotation);

        var serviceArgs = new java.util.ArrayList<String>();
        parentName.ifPresent(name -> {
            var parent = manifest.parent().orElseThrow();
            var pathVariable = ControllerUtil.parentPathVariable(parent);
            method.addParameter(ParameterSpec.builder(String.class, pathVariable)
                    .addAnnotation(PathVariable.class).build());
            serviceArgs.add(pathVariable);
        });
        var lookupParamSpec = ParameterSpec.builder(String.class, lookupVar)
                .addAnnotation(PathVariable.class);
        ControllerUtil.pathParameterAnnotation("The " + manifest.simpleName() + " " + lookupVar)
                .ifPresent(lookupParamSpec::addAnnotation);
        method.addParameter(lookupParamSpec.build());
        serviceArgs.add(lookupVar);
        CreateOrUpdateBinding.additionalKeys(createOrUpdate.createConstructor(),
                        createOrUpdate.updateManifest().element(), parentName)
                .forEach(name -> {
                    var paramSpec = ParameterSpec.builder(String.class, name)
                            .addAnnotation(PathVariable.class);
                    ControllerUtil.pathParameterAnnotation("The " + name)
                            .ifPresent(paramSpec::addAnnotation);
                    method.addParameter(paramSpec.build());
                    serviceArgs.add(name);
                });

        if (!bodyParams.isEmpty()) {
            var requestType = ClassName.get(
                    "%s.application".formatted(manifest.packageName()),
                    "Create%sRequest".formatted(manifest.simpleName()));
            method.addParameter(ParameterSpec.builder(requestType, "request")
                    .addAnnotation(Valid.class)
                    .addAnnotation(AnnotationSpec.builder(RequestBody.class).build())
                    .build());
            serviceArgs.add("request");
        }

        method.addStatement("var createdId = service.create($L)", String.join(", ", serviceArgs));
        method.addStatement("return $T.created($T.create($L + createdId)).build()",
                ResponseEntity.class, URI.class, redirectPath);

        return method.build();
    }
}
