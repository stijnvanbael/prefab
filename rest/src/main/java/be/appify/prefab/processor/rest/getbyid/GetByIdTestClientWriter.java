package be.appify.prefab.processor.rest.getbyid;

import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.MethodSpec;
import javax.lang.model.element.Modifier;
import org.springframework.http.MediaType;

import static be.appify.prefab.processor.TestClasses.MOCK_MVC_REQUEST_BUILDERS;
import static be.appify.prefab.processor.TestClasses.MOCK_MVC_RESULT_MATCHERS;

/** Writes HTTP test-client methods for aggregate lookups. */
public class GetByIdTestClientWriter {
    /** Writes the lookup client method from the frontend-neutral aggregate and operation descriptors. */
    public MethodSpec getByIdMethod(AggregateOperations aggregate, Operation.GetById operation) {
        var getById = operation.source().getAnnotation(GetById.class);
        var endpoint = RestEndpointSettings.resolve(operation.source(), GetById.class);
        var responseType = ClassName.get("%s.infrastructure.http".formatted(aggregate.packageName()),
                "%sResponse".formatted(aggregate.simpleName()));
        var method = MethodSpec.methodBuilder("get" + aggregate.simpleName() + "ById")
                .addModifiers(Modifier.PUBLIC)
                .returns(responseType)
                .addException(Exception.class)
                .addParameter(String.class, "id");
        aggregate.parent().ifPresent(parent -> method.addParameter(String.class, parent.field()));
        var urlArguments = aggregate.parent()
                .map(parent -> parent.field() + ", id")
                .orElse("id");
        return method.addStatement("""
                                var json = mockMvc.perform($T.$N($S, $L)$L
                                                .accept($T.APPLICATION_JSON))
                                        .andExpect($T.status().isOk())
                                        .andReturn()
                                        .getResponse()
                                        .getContentAsString()""",
                        MOCK_MVC_REQUEST_BUILDERS,
                        endpoint.method().toLowerCase(),
                        "/" + ControllerUtil.pathOf(aggregate) + endpoint.path(),
                        urlArguments,
                        ControllerUtil.withMockUser(getById.security()),
                        MediaType.class,
                        MOCK_MVC_RESULT_MATCHERS)
                .addStatement("return jsonMapper.readValue(json, $T.class)", responseType)
                .build();
    }

    /** Writes the lookup client method for a regular aggregate. */
    public MethodSpec getByIdMethod(ClassManifest manifest) {
        var getById = manifest.annotationsOfType(GetById.class).stream().findFirst().orElseThrow();
        var endpoint = RestEndpointSettings.resolve(
                manifest.element(), GetById.class);
        var returnType = ClassName.get(manifest.packageName() + ".infrastructure.http",
                "%sResponse".formatted(manifest.simpleName()));
        var method = MethodSpec.methodBuilder("get" + manifest.simpleName() + "ById")
                .addModifiers(Modifier.PUBLIC)
                .returns(returnType)
                .addException(Exception.class)
                .addParameter(String.class, "id");
        manifest.parent().ifPresent(parent -> method.addParameter(String.class, parent.name()));
        return method.addStatement("""
                                var json = mockMvc.perform($T.$N($S, $L)$L
                                                .accept($T.APPLICATION_JSON))
                                        .andExpect($T.status().isOk())
                                        .andReturn()
                                        .getResponse()
                                        .getContentAsString()""",
                        MOCK_MVC_REQUEST_BUILDERS,
                        endpoint.method().toLowerCase(),
                        "/" + ControllerUtil.pathOf(manifest) + endpoint.path(),
                        manifest.parent().map(parent -> parent.name() + ", ").orElse("") + "id",
                        ControllerUtil.withMockUser(getById.security()),
                        MediaType.class,
                        MOCK_MVC_RESULT_MATCHERS)
                .addStatement("return jsonMapper.readValue(json, $T.class)", returnType)
                .build();
    }

    /** Writes the lookup client method for a polymorphic aggregate. */
    public MethodSpec getByIdMethodForPolymorphic(PolymorphicAggregateManifest manifest) {
        var getById = manifest.annotationsOfType(GetById.class).stream().findFirst().orElseThrow();
        var endpoint = RestEndpointSettings.resolve(
                manifest.type().asElement(), GetById.class);
        var returnType = ControllerUtil.responseType(manifest);
        var method = MethodSpec.methodBuilder("get" + manifest.simpleName() + "ById")
                .addModifiers(Modifier.PUBLIC)
                .returns(returnType)
                .addException(Exception.class)
                .addParameter(String.class, "id");
        manifest.parent().ifPresent(parent -> method.addParameter(String.class, parent.name()));
        return method.addStatement("""
                                var json = mockMvc.perform($T.$N($S, $L)$L
                                                .accept($T.APPLICATION_JSON))
                                        .andExpect($T.status().isOk())
                                        .andReturn()
                                        .getResponse()
                                        .getContentAsString()""",
                        MOCK_MVC_REQUEST_BUILDERS,
                        endpoint.method().toLowerCase(),
                        "/" + ControllerUtil.pathOf(manifest) + endpoint.path(),
                        manifest.parent().map(parent -> parent.name() + ", ").orElse("") + "id",
                        ControllerUtil.withMockUser(getById.security()),
                        MediaType.class,
                        MOCK_MVC_RESULT_MATCHERS)
                .addStatement("return jsonMapper.readValue(json, $T.class)", returnType)
                .build();
    }
}
