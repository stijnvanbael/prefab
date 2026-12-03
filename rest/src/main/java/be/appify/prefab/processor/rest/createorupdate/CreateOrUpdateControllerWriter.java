package be.appify.prefab.processor.rest.createorupdate;

import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.ArrayList;
import javax.lang.model.element.Modifier;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;

import static be.appify.prefab.processor.rest.ControllerUtil.operationAnnotation;
import static be.appify.prefab.processor.rest.ControllerUtil.requestMapping;
import static be.appify.prefab.processor.rest.ControllerUtil.securedAnnotation;

class CreateOrUpdateControllerWriter {

    MethodSpec createOrUpdateMethod(AggregateManifest manifest, CreateOrUpdateManifest createOrUpdate, PrefabContext context) {
        var create = createOrUpdate.createConstructor().getAnnotation(Create.class);
        var endpoint = RestEndpointSettings.resolve(createOrUpdate.createConstructor(), Create.class);
        var lookupVar = createOrUpdate.lookupVariable();
        var redirectPath = ControllerUtil.locationPrefix(manifest.parent(), manifest.plural());
        var input = CreateOrUpdateInput.of(manifest, createOrUpdate, endpoint.path(), context);
        var requestParts = input.transport().body().stream()
                .flatMap(parameter -> context.requestParameterBuilder()
                        .buildMethodParameter(parameter, Frontend.REST).stream())
                .toList();

        var method = MethodSpec.methodBuilder("create")
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(requestMapping(endpoint.method(), endpoint.path(), requestParts))
                .returns(ParameterizedTypeName.get(ResponseEntity.class, Void.class));

        operationAnnotation("Create or update " + manifest.simpleName()).ifPresent(method::addAnnotation);
        securedAnnotation(create.security()).ifPresent(method::addAnnotation);

        var serviceArgs = new ArrayList<CodeBlock>();
        input.parent().ifPresent(name -> {
            var parent = manifest.parent().orElseThrow();
            var pathVariable = ControllerUtil.parentPathVariable(parent);
            method.addParameter(ParameterSpec.builder(String.class, pathVariable)
                    .addAnnotation(PathVariable.class).build());
            serviceArgs.add(CodeBlock.of("$N", pathVariable));
        });
        input.paths().forEach(name -> {
            var paramSpec = ParameterSpec.builder(String.class, name).addAnnotation(PathVariable.class);
            ControllerUtil.pathParameterAnnotation("The " + name).ifPresent(paramSpec::addAnnotation);
            method.addParameter(paramSpec.build());
        });
        serviceArgs.add(input.transport().keyValue(lookupVar));
        input.additionalKeys().stream().map(input.transport()::keyValue).forEach(serviceArgs::add);
        var sharedType = ClassName.get(manifest.packageName() + ".application",
                "Create%sRequest".formatted(manifest.simpleName()));
        if (!input.transport().body().isEmpty()) {
            var requestType = input.needsAdapter()
                    ? input.transport().writeAdapter(manifest.packageName(),
                            "Create%sHttpRequest".formatted(manifest.simpleName()), manifest.type().asElement())
                    : sharedType;
            method.addParameter(ParameterSpec.builder(requestType, "request")
                    .addAnnotation(Valid.class)
                    .addAnnotation(requestParts.isEmpty()
                            ? AnnotationSpec.builder(RequestBody.class).build()
                            : AnnotationSpec.builder(RequestPart.class).addMember("name", "$S", "body").build())
                    .build());
            requestParts.forEach(method::addParameter);
        }
        if (!input.shared().sharedBody().isEmpty()) {
            var request = input.needsAdapter() ? input.shared().sharedRequest(sharedType) : CodeBlock.of("request");
            serviceArgs.add(CodeBlock.of("$L$L", request, ControllerUtil.withCalls(requestParts, "")));
        }

        method.addStatement("var createdId = service.create($L)",
                serviceArgs.stream().collect(CodeBlock.joining(", ")));
        method.addStatement("return $T.created($T.create($L + createdId)).build()",
                ResponseEntity.class, URI.class, redirectPath);

        return method.build();
    }
}
