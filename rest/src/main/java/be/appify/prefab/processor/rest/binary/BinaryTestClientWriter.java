package be.appify.prefab.processor.rest.binary;

import be.appify.prefab.core.annotations.operation.Download;
import be.appify.prefab.processor.AnnotationManifest;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import com.palantir.javapoet.MethodSpec;
import java.util.Locale;
import javax.lang.model.element.Modifier;

import static be.appify.prefab.processor.TestClasses.MOCK_MVC_REQUEST_BUILDERS;
import static be.appify.prefab.processor.TestClasses.MOCK_MVC_RESULT_MATCHERS;
import static org.apache.commons.lang3.StringUtils.capitalize;

class BinaryTestClientWriter {
    MethodSpec downloadMethod(AggregateOperations aggregate, Operation.Download operation) {
        var endpoint = RestEndpointSettings.resolve(
                operation.source(), Download.class, "GET", "/{id}/" + operation.field());
        var download = operation.source().getAnnotation(Download.class);
        var method = MethodSpec.methodBuilder("download%s".formatted(capitalize(operation.field())))
                .addModifiers(Modifier.PUBLIC)
                .returns(byte[].class)
                .addException(Exception.class)
                .addParameter(String.class, "id");
        aggregate.parent().ifPresent(parent -> method.addParameter(String.class, parent.field()));
        return method.addStatement("""
                                return mockMvc.perform($T.$N($S, $L)$L)
                                        .andExpect($T.status().isOk())
                                        .andReturn()
                                        .getResponse()
                                        .getContentAsByteArray()""",
                        MOCK_MVC_REQUEST_BUILDERS,
                        endpoint.method().toLowerCase(Locale.ROOT),
                        "/" + ControllerUtil.pathOf(aggregate) + endpoint.path(),
                        aggregate.parent()
                                .map(parent -> parent.field() + ", id")
                                .orElse("id"),
                        ControllerUtil.withMockUser(download.security()),
                        MOCK_MVC_RESULT_MATCHERS)
                .build();
    }

    MethodSpec downloadMethod(ClassManifest manifest, VariableManifest field) {
        var endpoint = RestEndpointSettings.resolve(field.element(), Download.class, "GET", "/{id}/" + field.name());
        var security = field.getAnnotation(Download.class).map(AnnotationManifest::value).orElseThrow().security();
        MethodSpec.Builder method = MethodSpec.methodBuilder("download%s".formatted(capitalize(field.name())))
                .addModifiers(Modifier.PUBLIC)
                .returns(byte[].class)
                .addException(Exception.class)
                .addParameter(String.class, "id");
        manifest.parent().ifPresent(parent -> method.addParameter(String.class, parent.name()));
        return method
                .addStatement("""
                                return mockMvc.perform($T.$N($S, $L)$L)
                                .andExpect($T.status().isOk())
                                .andReturn()
                                .getResponse()
                                .getContentAsByteArray()""",
                        MOCK_MVC_REQUEST_BUILDERS,
                        endpoint.method().toLowerCase(Locale.ROOT),
                        "/" + ControllerUtil.pathOf(manifest) + endpoint.path(),
                        manifest.parent().map(parent -> parent.name() + ", ").orElse("") + "id",
                        ControllerUtil.withMockUser(security),
                        MOCK_MVC_RESULT_MATCHERS)
                .build();
    }
}
