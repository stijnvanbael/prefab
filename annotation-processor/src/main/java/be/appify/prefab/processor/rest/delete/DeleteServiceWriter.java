package be.appify.prefab.processor.rest.delete;

import be.appify.prefab.core.problem.NotFoundException;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.owner.OwnerScoping;
import com.palantir.javapoet.MethodSpec;

import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;

import static org.apache.commons.text.WordUtils.uncapitalize;

class DeleteServiceWriter {
    MethodSpec deleteMethod(AggregateManifest manifest) {
        var repositoryName = uncapitalize(manifest.simpleName()) + "Repository";
        var tenantField = manifest.tenantIdField();
        var method = MethodSpec.methodBuilder("delete")
                .addModifiers(Modifier.PUBLIC)
                .addParameter(String.class, "id")
                .addStatement(
                        "log.debug($S, $T.class.getSimpleName(), id)", "Deleting {} with id: {}",
                        manifest.className());
        if (tenantField.isPresent()) {
            var tf = tenantField.get();
            method.addStatement(
                    """
                            $N.findById(id)
                                    .filter(aggregate -> tenantContextProvider.currentTenantId().isEmpty()
                                            || aggregate.$N().equals(tenantContextProvider.currentTenantId().get()))$L
                                    .orElseThrow(() -> new $T($S + id))""",
                    repositoryName, tf.name(), OwnerScoping.filter(manifest, "aggregate"), NotFoundException.class,
                    manifest.simpleName() + " with id ");
        } else {
            method.addStatement(
                    "$N.findById(id)$L"
                            + ".orElseThrow(() -> new $T($S + id))",
                    repositoryName, OwnerScoping.filter(manifest, "aggregate"), NotFoundException.class,
                    manifest.simpleName() + " with id ");
        }
        method.addStatement("$N.deleteById(id)", repositoryName);
        return method.build();
    }

    public MethodSpec deleteMethod(AggregateManifest manifest, ExecutableElement method) {
        var repositoryName = uncapitalize(manifest.simpleName()) + "Repository";
        var tenantField = manifest.tenantIdField();
        var builder = MethodSpec.methodBuilder("delete")
                .addModifiers(Modifier.PUBLIC)
                .addParameter(String.class, "id")
                .addStatement(
                        "log.debug($S, $T.class.getSimpleName(), id)", "Deleting {} with id: {}",
                        manifest.className());
        if (tenantField.isPresent()) {
            var tf = tenantField.get();
            builder.addStatement(
                    """
                            var aggregate = $N.findById(id)
                                    .filter(found -> tenantContextProvider.currentTenantId().isEmpty()
                                            || found.$N().equals(tenantContextProvider.currentTenantId().get()))$L
                                    .orElseThrow(() -> new $T($S + id))""",
                    repositoryName, tf.name(), OwnerScoping.filter(manifest, "found"), NotFoundException.class,
                    manifest.simpleName() + " with id ");
            builder.addStatement("aggregate.$N()", method.getSimpleName());
        } else {
            builder.addStatement(
                    "var aggregate = $N.findById(id)$L"
                            + ".orElseThrow(() -> new $T($S + id))",
                    repositoryName, OwnerScoping.filter(manifest, "found"), NotFoundException.class,
                    manifest.simpleName() + " with id ");
            builder.addStatement("aggregate.$N()", method.getSimpleName());
        }
        builder.addStatement("$N.deleteById(id)", repositoryName);
        return builder.build();
    }

    MethodSpec deleteMethodForPolymorphic(PolymorphicAggregateManifest manifest) {
        return MethodSpec.methodBuilder("delete")
                .addModifiers(Modifier.PUBLIC)
                .addParameter(String.class, "id")
                .addStatement(
                        "log.debug($S, $T.class.getSimpleName(), id)", "Deleting {} with id: {}",
                        manifest.className())
                .addStatement(
                        "$NRepository.findById(id).orElseThrow(() -> new $T($S + id))",
                        uncapitalize(manifest.simpleName()), NotFoundException.class, manifest.simpleName() + " with id ")
                .addStatement("$NRepository.deleteById(id)", uncapitalize(manifest.simpleName()))
                .build();
    }
}
