package be.appify.prefab.processor.rest.autocomplete;

import be.appify.prefab.core.annotations.operation.Autocomplete;
import com.palantir.javapoet.AnnotationSpec;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.ParameterizedTypeName;

import javax.lang.model.element.Modifier;
import java.util.List;
import java.util.function.Predicate;

import static be.appify.prefab.processor.CaseUtil.toPascalCase;
import static be.appify.prefab.processor.rest.ControllerUtil.operationAnnotation;
import static be.appify.prefab.processor.rest.ControllerUtil.requestMapping;
import static be.appify.prefab.processor.rest.ControllerUtil.securedAnnotation;

class AutocompleteControllerWriter {

    List<MethodSpec> autocompleteMethods(AggregateOperations aggregate, List<Operation> exposed) {
        return exposed.stream()
                .filter(Operation.Autocomplete.class::isInstance)
                .map(Operation.Autocomplete.class::cast)
                .map(operation -> {
                    var annotation = operation.source().getAnnotation(Autocomplete.class);
                    return autocompleteMethod(
                            aggregate.simpleName(),
                            operation.field(),
                            RestAutocomplete.endpoint(operation.source(), operation.field()),
                            operation.limit(),
                            annotation.security());
                })
                .toList();
    }

    List<MethodSpec> autocompleteMethods(ClassManifest manifest, Predicate<String> exposed) {
        return manifest.fields().stream()
                .filter(field -> exposed.test(field.name()))
                .map(field -> field.getAnnotation(Autocomplete.class)
                        .map(annotation -> autocompleteMethod(
                                manifest.simpleName(),
                                field.name(),
                                RestAutocomplete.endpoint(field.element(), field.name()),
                                annotation.value().limit(),
                                annotation.value().security())))
                .flatMap(java.util.Optional::stream)
                .toList();
    }

    private MethodSpec autocompleteMethod(
            String aggregateName,
            String fieldName,
            RestEndpointSettings.Settings endpoint,
            int defaultLimit,
            be.appify.prefab.core.annotations.operation.Security security
    ) {
        var methodName = "autocompleteBy" + toPascalCase(fieldName);
        var responseType = ParameterizedTypeName.get(ClassName.get(List.class), ClassName.get(String.class));
        var method = MethodSpec.methodBuilder(methodName)
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(requestMapping(endpoint.method(), endpoint.path()))
                .returns(ParameterizedTypeName.get(ClassName.get("org.springframework.http", "ResponseEntity"), responseType))
                .addParameter(ParameterSpec.builder(String.class, "query")
                        .addAnnotation(ClassName.get("org.springframework.web.bind.annotation", "RequestParam"))
                        .build())
                .addParameter(ParameterSpec.builder(int.class, "page")
                        .addAnnotation(requestParamWithDefault("0"))
                        .build())
                .addParameter(ParameterSpec.builder(int.class, "limit")
                        .addAnnotation(requestParamWithDefault(String.valueOf(defaultLimit)))
                        .build())
                .addStatement("return $T.ok(service.$N(query, page, limit))",
                        ClassName.get("org.springframework.http", "ResponseEntity"), methodName);

        operationAnnotation("Autocomplete " + aggregateName + " " + fieldName).ifPresent(method::addAnnotation);
        securedAnnotation(security).ifPresent(method::addAnnotation);
        return method.build();
    }

    private AnnotationSpec requestParamWithDefault(String defaultValue) {
        return AnnotationSpec.builder(ClassName.get("org.springframework.web.bind.annotation", "RequestParam"))
                .addMember("defaultValue", "$S", defaultValue)
                .build();
    }
}
