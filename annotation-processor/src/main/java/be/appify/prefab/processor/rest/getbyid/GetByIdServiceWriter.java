package be.appify.prefab.processor.rest.getbyid;

import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import com.palantir.javapoet.TypeName;

import javax.lang.model.element.Modifier;
import java.util.Optional;

import static org.apache.commons.text.WordUtils.uncapitalize;

class GetByIdServiceWriter {
    MethodSpec getByIdMethod(AggregateManifest manifest) {
        TypeName typeName = manifest.type().asTypeName();
        var tenantField = manifest.tenantIdField();
        var method = MethodSpec.methodBuilder("getById")
                .addModifiers(Modifier.PUBLIC)
                .addParameter(String.class, "id")
                .returns(ParameterizedTypeName.get(ClassName.get(Optional.class), typeName))
                .addStatement("log.debug($S, $T.class.getSimpleName(), id)", "Getting {} by id: {}",
                        manifest.className());
        if (tenantField.isPresent()) {
            var tf = tenantField.get();
            method.addStatement(
                    "return $NRepository.findById(id)"
                            + ".filter(aggregate -> tenantContextProvider.currentTenantId().isEmpty()"
                            + " || aggregate.$N().equals(tenantContextProvider.currentTenantId().get()))",
                    uncapitalize(manifest.simpleName()),
                    tf.name());
        } else {
            method.addStatement(
                    "return %sRepository.findById(id)".formatted(uncapitalize(manifest.simpleName())));
        }
        return method.build();
    }

    MethodSpec getByIdMethod(PolymorphicAggregateManifest manifest) {
        TypeName typeName = manifest.type().asTypeName();
        return MethodSpec.methodBuilder("getById")
                .addModifiers(Modifier.PUBLIC)
                .addParameter(String.class, "id")
                .returns(ParameterizedTypeName.get(ClassName.get(Optional.class), typeName))
                .addStatement("log.debug($S, $T.class.getSimpleName(), id)", "Getting {} by id: {}",
                        manifest.className())
                .addStatement(
                        "return %sRepository.findById(id)".formatted(uncapitalize(manifest.simpleName())))
                .build();
    }
}

