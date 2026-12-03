package be.appify.prefab.processor.rest.autocomplete;

import be.appify.prefab.core.annotations.operation.Autocomplete;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import org.springframework.data.domain.Pageable;

import javax.lang.model.element.Modifier;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

import static be.appify.prefab.processor.CaseUtil.toPascalCase;
import static be.appify.prefab.processor.TestClasses.MOCK_MVC_REQUEST_BUILDERS;
import static be.appify.prefab.processor.TestClasses.MOCK_MVC_RESULT_MATCHERS;

class AutocompleteTestClientWriter {

    List<MethodSpec> autocompleteMethods(AggregateOperations aggregate, List<Operation> exposed) {
        return exposed.stream()
                .filter(Operation.Autocomplete.class::isInstance)
                .map(Operation.Autocomplete.class::cast)
                .flatMap(operation -> autocompleteMethods(
                        aggregate,
                        operation.field(),
                        RestAutocomplete.endpoint(operation.source(), operation.field()),
                        operation.source().getAnnotation(Autocomplete.class).security()).stream())
                .toList();
    }

    List<MethodSpec> autocompleteMethods(ClassManifest manifest, Predicate<String> exposed) {
        return manifest.fields().stream()
                .filter(field -> exposed.test(field.name()))
                .map(field -> field.getAnnotation(Autocomplete.class)
                        .map(annotation -> autocompleteMethods(
                                manifest,
                                field.name(),
                                RestAutocomplete.endpoint(field.element(), field.name()),
                                annotation.value().security())))
                .flatMap(java.util.Optional::stream)
                .flatMap(List::stream)
                .toList();
    }

    private List<MethodSpec> autocompleteMethods(
            ClassManifest manifest,
            String fieldName,
            RestEndpointSettings.Settings endpoint,
            be.appify.prefab.core.annotations.operation.Security security
    ) {
        return autocompleteMethods(
                ControllerUtil.pathOf(manifest),
                manifest.parent().map(parent -> parent.name()),
                fieldName,
                endpoint,
                security);
    }

    private List<MethodSpec> autocompleteMethods(
            AggregateOperations aggregate,
            String fieldName,
            RestEndpointSettings.Settings endpoint,
            be.appify.prefab.core.annotations.operation.Security security
    ) {
        return autocompleteMethods(
                ControllerUtil.pathOf(aggregate),
                aggregate.parent().map(parent -> parent.field()),
                fieldName,
                endpoint,
                security);
    }

    private List<MethodSpec> autocompleteMethods(
            String basePath,
            java.util.Optional<String> parentParameter,
            String fieldName,
            RestEndpointSettings.Settings endpoint,
            be.appify.prefab.core.annotations.operation.Security security
    ) {
        var methodName = "autocompleteBy" + toPascalCase(fieldName);
        var returnType = ParameterizedTypeName.get(ClassName.get(List.class), ClassName.get(String.class));

        var pagedMethod = MethodSpec.methodBuilder(methodName)
                .addModifiers(Modifier.PUBLIC)
                .returns(returnType)
                .addParameter(String.class, "query")
                .addParameter(Pageable.class, "pageable")
                .addException(Exception.class);

        parentParameter.ifPresent(parent -> pagedMethod.addParameter(String.class, parent));
        parentParameter.ifPresentOrElse(
                parent -> pagedMethod.addStatement("var request = $T.$N($S, $N)$L",
                        MOCK_MVC_REQUEST_BUILDERS,
                        endpoint.method().toLowerCase(Locale.ROOT),
                        "/" + basePath + endpoint.path(),
                        parent,
                        ControllerUtil.withMockUser(security)),
                () -> pagedMethod.addStatement("var request = $T.$N($S)$L",
                        MOCK_MVC_REQUEST_BUILDERS,
                        endpoint.method().toLowerCase(Locale.ROOT),
                        "/" + basePath + endpoint.path(),
                        ControllerUtil.withMockUser(security)));
        pagedMethod.addCode("""
                if (query != null) {
                    request.queryParam("query", query);
                }
                if (pageable != null && pageable.isPaged()) {
                    request.queryParam("page", String.valueOf(pageable.getPageNumber()))
                           .queryParam("limit", String.valueOf(pageable.getPageSize()));
                }
                """);

        var unpagedMethod = MethodSpec.methodBuilder(methodName)
                .addModifiers(Modifier.PUBLIC)
                .returns(returnType)
                .addParameter(String.class, "query")
                .addException(Exception.class);
        parentParameter.ifPresent(parent -> unpagedMethod.addParameter(String.class, parent));
        var unpagedArguments = parentParameter
                .map(parent -> "query, null, " + parent)
                .orElse("query, null");
        unpagedMethod.addStatement("return $N($L)", methodName, unpagedArguments);

        return List.of(
                unpagedMethod.build(),
                pagedMethod.addStatement("""
                                var json = mockMvc.perform(request.accept($T.APPLICATION_JSON))
                                        .andExpect($T.status().isOk())
                                        .andReturn()
                                        .getResponse()
                                        .getContentAsString()""",
                                ClassName.get("org.springframework.http", "MediaType"),
                                MOCK_MVC_RESULT_MATCHERS)
                        .addStatement("return jsonMapper.readValue(json, new $T() {})",
                                ParameterizedTypeName.get(ClassName.get("tools.jackson.core.type", "TypeReference"), returnType))
                        .build());
    }

}
