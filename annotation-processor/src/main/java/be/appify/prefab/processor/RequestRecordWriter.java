package be.appify.prefab.processor;

import be.appify.prefab.core.api.PrefabInternal;
import be.appify.prefab.core.domain.Binary;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.TypeName;
import com.palantir.javapoet.TypeSpec;
import java.util.List;
import java.util.stream.Collectors;
import javax.lang.model.element.Modifier;

import static org.apache.commons.text.WordUtils.capitalize;

/** Builds shared application request records. */
@PrefabInternal
public final class RequestRecordWriter {
    private RequestRecordWriter() {
    }

    /**
     * Builds a request record and its builder.
     *
     * @param name the request class name
     * @param fields the request fields
     * @param parameterBuilder the parameter builder
     * @param builderSetterPrefix the builder setter prefix
     * @return the request record
     */
    public static TypeSpec writeRecord(ClassName name, List<VariableManifest> fields,
            RequestParameterBuilder parameterBuilder, String builderSetterPrefix) {
        var constructorParams = fields.stream()
                .flatMap(param -> parameterBuilder.buildBodyParameter(param)
                        .or(() -> parameterBuilder.buildSharedMethodParameter(param))
                        .stream())
                .toList();
        var type = TypeSpec.recordBuilder(name)
                .addModifiers(Modifier.PUBLIC)
                .recordConstructor(MethodSpec.compactConstructorBuilder()
                        .addParameters(constructorParams)
                        .build());
        type.addMethods(fields.stream()
                .filter(field -> field.type().is(Binary.class)
                        || parameterBuilder.buildSharedMethodParameter(field).isPresent())
                .flatMap(field -> parameterBuilder.buildBodyParameter(field).stream())
                .map(parameter -> ParameterSpec.builder(parameter.type(), parameter.name()).build())
                .map(parameter -> withMethod(name, parameter, constructorParams, fields, builderSetterPrefix))
                .toList());
        new BuilderWriter(builderSetterPrefix).enrichWithBuilder(type, name, constructorParams);
        return type.build();
    }

    private static MethodSpec withMethod(TypeName type, ParameterSpec parameter, List<ParameterSpec> components,
            List<VariableManifest> fields, String setterPrefix) {
        var setter = setterPrefix.isEmpty() ? parameter.name() : setterPrefix + capitalize(parameter.name());
        var method = MethodSpec.methodBuilder("with%s".formatted(capitalize(parameter.name())))
                .addModifiers(Modifier.PUBLIC)
                .returns(type)
                .addParameter(parameter);
        if (components.stream().anyMatch(component ->
                component.name().equals(parameter.name()) && component.type().equals(parameter.type()))) {
            method.addStatement("return toBuilder().$N($N).build()", setter, parameter.name());
        } else {
            method.addStatement("return new $T($L)", type, fields.stream()
                    .map(VariableManifest::name)
                    .collect(Collectors.joining(", ")));
        }
        return method.build();
    }
}
