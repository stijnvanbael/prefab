package be.appify.prefab.processor.rest.delete;

import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import com.palantir.javapoet.MethodSpec;
import java.util.List;
import javax.lang.model.element.Modifier;

import static be.appify.prefab.processor.TestClasses.MOCK_MVC_REQUEST_BUILDERS;
import static be.appify.prefab.processor.TestClasses.MOCK_MVC_RESULT_MATCHERS;

class DeleteTestClientWriter {
    List<MethodSpec> deleteMethods(ClassManifest manifest) {
        return List.of(deleteMethod(manifest), whenVariant(manifest), givenVariant(manifest));
    }

    List<MethodSpec> deleteMethodsForPolymorphic(PolymorphicAggregateManifest manifest) {
        return List.of(
                deleteMethodForPolymorphic(manifest),
                whenVariantForPolymorphic(manifest),
                givenVariantForPolymorphic(manifest));
    }

    private MethodSpec whenVariant(ClassManifest manifest) {
        return variant(manifest, "whenDeleting" + manifest.simpleName());
    }

    private MethodSpec givenVariant(ClassManifest manifest) {
        return variant(manifest, "given" + manifest.simpleName() + "Deleted");
    }

    private static MethodSpec variant(ClassManifest manifest, String methodName) {
        var method = MethodSpec.methodBuilder(methodName)
                .addModifiers(Modifier.PUBLIC)
                .returns(void.class)
                .addParameter(String.class, "id");
        manifest.parent().ifPresent(parent -> method.addParameter(String.class, parent.name()));
        return method
                .addException(Exception.class)
                .addStatement("delete$L($L)",
                        manifest.simpleName(),
                        "id" + manifest.parent().map(parent -> ", " + parent.name()).orElse(""))
                .build();
    }

    private static MethodSpec deleteMethod(ClassManifest manifest) {
        var typeDelete = manifest.annotationsOfType(Delete.class).stream().findFirst();
        var methodElement = manifest.methodsWith(Delete.class).stream().findFirst();
        var source = typeDelete.isPresent() ? manifest.element() : methodElement.orElseThrow();
        var delete = typeDelete.orElseGet(() -> methodElement.orElseThrow().getAnnotation(Delete.class));
        var endpoint = RestEndpointSettings.resolve(source, Delete.class);
        var method = MethodSpec.methodBuilder("delete" + manifest.simpleName())
                .addModifiers(Modifier.PUBLIC)
                .returns(void.class)
                .addParameter(String.class, "id");
        manifest.parent().ifPresent(parent -> method.addParameter(String.class, parent.name()));
        return method
                .addException(Exception.class)
                .addStatement("""
                                mockMvc.perform($T.$N($S, $L)$L)
                                        .andExpect($T.status().isNoContent())""",
                        MOCK_MVC_REQUEST_BUILDERS,
                        endpoint.method().toLowerCase(),
                        "/" + ControllerUtil.pathOf(manifest) + endpoint.path(),
                        manifest.parent().map(parent -> parent.name() + ", ").orElse("") + "id",
                        ControllerUtil.withMockUser(delete.security()),
                        MOCK_MVC_RESULT_MATCHERS)
                .build();
    }

    private static MethodSpec deleteMethodForPolymorphic(PolymorphicAggregateManifest manifest) {
        var delete = manifest.annotationsOfType(Delete.class).stream().findFirst().orElseThrow();
        var endpoint = RestEndpointSettings.resolve(
                manifest.type().asElement(), Delete.class);
        var method = MethodSpec.methodBuilder("delete" + manifest.simpleName())
                .addModifiers(Modifier.PUBLIC)
                .returns(void.class)
                .addParameter(String.class, "id");
        manifest.parent().ifPresent(parent -> method.addParameter(String.class, parent.name()));
        return method
                .addException(Exception.class)
                .addStatement("""
                                mockMvc.perform($T.$N($S, $L)$L)
                                        .andExpect($T.status().isNoContent())""",
                        MOCK_MVC_REQUEST_BUILDERS,
                        endpoint.method().toLowerCase(),
                        "/" + ControllerUtil.pathOf(manifest) + endpoint.path(),
                        manifest.parent().map(parent -> parent.name() + ", ").orElse("") + "id",
                        ControllerUtil.withMockUser(delete.security()),
                        MOCK_MVC_RESULT_MATCHERS)
                .build();
    }

    private static MethodSpec whenVariantForPolymorphic(PolymorphicAggregateManifest manifest) {
        return variantForPolymorphic(manifest, "whenDeleting" + manifest.simpleName());
    }

    private static MethodSpec givenVariantForPolymorphic(PolymorphicAggregateManifest manifest) {
        return variantForPolymorphic(manifest, "given" + manifest.simpleName() + "Deleted");
    }

    private static MethodSpec variantForPolymorphic(PolymorphicAggregateManifest manifest, String methodName) {
        var method = MethodSpec.methodBuilder(methodName)
                .addModifiers(Modifier.PUBLIC)
                .returns(void.class)
                .addParameter(String.class, "id");
        manifest.parent().ifPresent(parent -> method.addParameter(String.class, parent.name()));
        return method
                .addException(Exception.class)
                .addStatement("delete$L($L)",
                        manifest.simpleName(),
                        "id" + manifest.parent().map(parent -> ", " + parent.name()).orElse(""))
                .build();
    }
}
