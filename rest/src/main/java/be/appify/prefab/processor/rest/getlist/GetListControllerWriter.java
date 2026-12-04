package be.appify.prefab.processor.rest.getlist;

import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.SortOrder;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.operation.SortSpec;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import com.palantir.javapoet.TypeName;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.data.web.SortDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static be.appify.prefab.processor.rest.ControllerUtil.operationAnnotation;
import static be.appify.prefab.processor.rest.ControllerUtil.requestMapping;
import static be.appify.prefab.processor.rest.ControllerUtil.responseType;
import static be.appify.prefab.processor.rest.ControllerUtil.securedAnnotation;
import static be.appify.prefab.processor.rest.getlist.GetListUtil.filterPropertiesOf;
import static javax.lang.model.element.Modifier.PUBLIC;
import static org.apache.commons.text.WordUtils.uncapitalize;

class GetListControllerWriter {

    MethodSpec getListMethod(AggregateOperations aggregate, Operation.GetList operation) {
        var getList = operation.source().getAnnotation(GetList.class);
        var endpoint = RestEndpointSettings.resolve(operation.source(), GetList.class);
        var responseType = ClassName.get(
                "%s.infrastructure.http".formatted(aggregate.packageName()),
                "%sResponse".formatted(aggregate.simpleName()));
        var method = MethodSpec.methodBuilder("getList")
                .addModifiers(PUBLIC)
                .addAnnotation(requestMapping(endpoint.method(), endpoint.path()))
                .returns(ParameterizedTypeName.get(
                        ClassName.get(ResponseEntity.class),
                        ParameterizedTypeName.get(ClassName.get(PagedModel.class), responseType)));
        operationAnnotation("List " + aggregate.plural()).ifPresent(method::addAnnotation);
        securedAnnotation(getList.security()).ifPresent(method::addAnnotation);
        aggregate.parent().ifPresent(parent -> method.addParameter(parentParameter(parent.pathVariable())));
        method.addParameter(pageableParameter(operation.defaultSort()));
        operation.filters().forEach(filter ->
                method.addParameter(ParameterSpec.builder(filter.type(), filter.name()).build()));

        var arguments = new ArrayList<String>();
        if (aggregate.isPolymorphic()) {
            aggregate.parent().ifPresent(parent -> arguments.add(parent.pathVariable()));
        }
        arguments.add("pageable");
        if (!aggregate.isPolymorphic()) {
            aggregate.parent().ifPresent(parent -> arguments.add(parent.pathVariable()));
        }
        arguments.addAll(operation.filters().stream().map(filter -> filter.name()).toList());
        var serviceArguments = String.join(", ", arguments);
        return method.addStatement("return $T.ok(new $T(service.getList($L).map($T::from)))",
                        ResponseEntity.class, PagedModel.class, serviceArguments, responseType)
                .build();
    }

    MethodSpec getListMethod(ClassManifest manifest, GetList getList) {
        var filters = filterPropertiesOf(manifest);
        var endpoint = RestEndpointSettings.resolve(manifest.element(), GetList.class);

        var responseType = responseType(manifest);
        var method = MethodSpec.methodBuilder("getList")
                .addModifiers(PUBLIC)
                .addAnnotation(requestMapping(endpoint.method(), endpoint.path()))
                .returns(ParameterizedTypeName.get(
                        ClassName.get(ResponseEntity.class),
                        ParameterizedTypeName.get(
                                ClassName.get(PagedModel.class),
                                responseType)));
        operationAnnotation("List " + manifest.plural()).ifPresent(method::addAnnotation);
        securedAnnotation(getList.security()).ifPresent(method::addAnnotation);
        manifest.parent().ifPresent(parent -> method.addParameter(parentParameter(parent)));
        var parameters = getListParameters(manifest);
        method.addParameter(pageableParameter(getList));
        if (!filters.isEmpty()) {
            for (var filter : filters) {
                method.addParameter(ParameterSpec.builder(
                                filterParamType(filter),
                                filter.parameterName())
                        .build());
            }
            method.addStatement("return $T.ok(new $T(service.getList($L, $L).map($T::from)))",
                    ResponseEntity.class, PagedModel.class, parameters, String.join(", ",
                            filters.stream().map(GetListUtil.FilterManifest::parameterName).toList()), responseType);
            return method.build();
        } else {
            return method.addStatement("return $T.ok(new $T(service.getList($L).map($T::from)))",
                            ResponseEntity.class, PagedModel.class, parameters, responseType)
                    .build();
        }
    }

    private static ParameterSpec pageableParameter(GetList getList) {
        var parameter = ParameterSpec.builder(Pageable.class, "pageable");
        var defaultSort = getList.sorted();
        if (defaultSort.length > 0) {
            var sortDefaults = Stream.of(defaultSort)
                    .map(order -> AnnotationSpec.builder(SortDefault.class)
                            .addMember("sort", "$S", order.property())
                            .addMember("direction", "$T.$L", Sort.Direction.class, springDirection(order.direction()))
                            .build())
                    .map(annotation -> CodeBlock.of("$L", annotation))
                    .collect(CodeBlock.joining(", "));
            parameter.addAnnotation(AnnotationSpec.builder(SortDefault.SortDefaults.class)
                    .addMember("value", "{$L}", sortDefaults)
                    .build());
        }
        return parameter.build();
    }

    private static Sort.Direction springDirection(SortOrder.Direction direction) {
        return switch (direction) {
            case ASCENDING -> Sort.Direction.ASC;
            case DESCENDING -> Sort.Direction.DESC;
        };
    }

    private ParameterSpec parentParameter(VariableManifest parent) {
        return ParameterSpec.builder(String.class, ControllerUtil.parentPathVariable(parent))
                .addAnnotation(PathVariable.class)
                .build();
    }

    private static ParameterSpec parentParameter(String pathVariable) {
        return ParameterSpec.builder(String.class, pathVariable)
                .addAnnotation(PathVariable.class)
                .build();
    }

    private static ParameterSpec pageableParameter(List<SortSpec> defaultSort) {
        var parameter = ParameterSpec.builder(Pageable.class, "pageable");
        if (!defaultSort.isEmpty()) {
            var sortDefaults = defaultSort.stream()
                    .map(order -> AnnotationSpec.builder(SortDefault.class)
                            .addMember("sort", "$S", order.property())
                            .addMember("direction", "$T.$L", Sort.Direction.class,
                                    order.descending() ? "DESC" : "ASC")
                            .build())
                    .map(annotation -> CodeBlock.of("$L", annotation))
                    .collect(CodeBlock.joining(", "));
            parameter.addAnnotation(AnnotationSpec.builder(SortDefault.SortDefaults.class)
                    .addMember("value", "{$L}", sortDefaults)
                    .build());
        }
        return parameter.build();
    }

    private static TypeName filterParamType(GetListUtil.FilterManifest filter) {
        return GetListUtil.filterParameterType(filter);
    }

    private static String getListParameters(ClassManifest manifest) {
        var parameters = new ArrayList<>(List.of("pageable"));
        manifest.parent().ifPresent(parent -> parameters.add(ControllerUtil.parentPathVariable(parent)));
        return String.join(", ", parameters);
    }

    MethodSpec getListMethod(PolymorphicAggregateManifest manifest, GetList getList) {
        var responseType = responseType(manifest);
        var endpoint = RestEndpointSettings.resolve(
                manifest.type().asElement(), GetList.class);
        var method = MethodSpec.methodBuilder("getList")
                .addModifiers(PUBLIC)
                .addAnnotation(requestMapping(endpoint.method(), endpoint.path()))
                .returns(ParameterizedTypeName.get(
                        ClassName.get(ResponseEntity.class),
                        ParameterizedTypeName.get(ClassName.get(PagedModel.class), responseType)));
        operationAnnotation("List " + manifest.plural()).ifPresent(method::addAnnotation);
        securedAnnotation(getList.security()).ifPresent(method::addAnnotation);
        manifest.parent().ifPresent(parent -> method.addParameter(parentParameter(parent)));
        method.addParameter(pageableParameter(getList));
        var serviceArgs = manifest.parent()
                .map(parent -> ControllerUtil.parentPathVariable(parent) + ", pageable")
                .orElse("pageable");
        return method
                .addStatement("return $T.ok(new $T(service.getList($L).map($T::from)))",
                        ResponseEntity.class, PagedModel.class, serviceArgs, responseType)
                .build();
    }
}
