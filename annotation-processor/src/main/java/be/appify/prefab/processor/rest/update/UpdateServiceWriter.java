package be.appify.prefab.processor.rest.update;

import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.audit.AuditFields;
import be.appify.prefab.processor.owner.OwnerScoping;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import jakarta.validation.Valid;
import java.util.Optional;
import javax.lang.model.element.Modifier;

import static org.apache.commons.text.WordUtils.capitalize;
import static org.apache.commons.text.WordUtils.uncapitalize;

class UpdateServiceWriter {
    MethodSpec updateMethod(AggregateManifest manifest, UpdateBinding update, PrefabContext context) {
        var method = MethodSpec.methodBuilder(update.operationName())
                .addModifiers(Modifier.PUBLIC)
                .returns(ParameterizedTypeName.get(ClassName.get(Optional.class), manifest.type().asTypeName()))
                .addParameter(String.class, "id");
        update.pathParameters().forEach(p -> method.addParameter(String.class, p.name()));
        if (!update.requestParameters().isEmpty()) {
            method.addParameter(ParameterSpec.builder(
                            ClassName.get("%s.application".formatted(manifest.packageName()), "%s%sRequest".formatted(
                                    manifest.simpleName(), capitalize(update.operationName()))), "request")
                    .addAnnotation(Valid.class)
                    .build());
        }
        method.addStatement("log.debug($S, $T.class.getSimpleName(), id)", "Updating {} with id: {}",
                manifest.className());
        if (update.asyncCommit()) {
            var domainCallBlock = buildDomainCallBlock(update, context);
            updateAsync(manifest, method, uncapitalize(manifest.simpleName()) + "Repository",
                    domainCallBlock);
            return method.build();
        }
        var domainCallBlock = buildDomainCallBlock(update, context);
        var aggregateFunction = buildAggregateFunction(update, domainCallBlock);
        var repositoryName = uncapitalize(manifest.simpleName()) + "Repository";
        var tenantField = manifest.tenantIdField();
        var hasAudit = AuditFields.hasAuditFields(manifest);
        if (tenantField.isPresent() && hasAudit) {
            updateWithTenantAndAudit(manifest, method, repositoryName, tenantField.get(), aggregateFunction);
        } else if (tenantField.isPresent()) {
            updateWithTenant(manifest, method, repositoryName, tenantField.get(), aggregateFunction);
        } else if (hasAudit) {
            updateWithAudit(manifest, method, repositoryName, aggregateFunction);
        } else {
            updateBasic(manifest, method, repositoryName, aggregateFunction);
        }
        return method.build();
    }

    private static void updateAsync(
            AggregateManifest manifest,
            MethodSpec.Builder method,
            String repositoryName,
            CodeBlock domainCallBlock
    ) {
        method.addStatement("""
                        return $N.findById(id)$L$L.map(aggregate -> {
                            $L
                            return aggregate;
                        })""",
                repositoryName,
                tenantFilter(manifest),
                OwnerScoping.filter(manifest, "aggregate"),
                domainCallBlock);
    }

    private static CodeBlock tenantFilter(AggregateManifest manifest) {
        return manifest.tenantIdField()
                .map(tenant -> CodeBlock.of("""

                        .filter(aggregate -> tenantContextProvider.currentTenantId().isEmpty()
                                || aggregate.$N().equals(tenantContextProvider.currentTenantId().get()))""",
                        tenant.name()))
                .orElseGet(() -> CodeBlock.of(""));
    }

    private CodeBlock buildAggregateFunction(UpdateBinding update, CodeBlock domainCallBlock) {
        var requestParamNames = update.requestParameters().stream()
                .map(VariableManifest::name)
                .collect(java.util.stream.Collectors.toSet());
        var body = CodeBlock.builder();
        update.aggregateParameters().forEach(param -> {
            var repositoryName = uncapitalize(topLevelName(param.type().simpleName())) + "Repository";
            if (requestParamNames.contains(param.name())) {
                body.add("var $N = $N.findById(request.$NId()).orElseThrow();\n",
                        param.name(), repositoryName, param.name());
            } else {
                body.add("var $N = $N.findById(aggregate.$N().id()).orElseThrow();\n",
                        param.name(), repositoryName, param.name());
            }
        });
        update.parentEntityParameters().forEach(param -> {
            var repositoryName = uncapitalize(topLevelName(param.type().simpleName())) + "Repository";
            body.add(parentEntityLookup(param, repositoryName));
        });
        body.add(domainCallBlock);
        return body.build();
    }

    private CodeBlock buildParentEntityLookups(UpdateBinding update) {
        var body = CodeBlock.builder();
        update.parentEntityParameters().forEach(param -> {
            var repositoryName = uncapitalize(topLevelName(param.type().simpleName())) + "Repository";
            body.add(parentEntityLookup(param, repositoryName));
        });
        return body.build();
    }

    private static CodeBlock parentEntityLookup(VariableManifest param, String repositoryName) {
        return CodeBlock.of("var $N = ($T) $N.findById(aggregate.$N().id()).orElseThrow();\n",
                param.name(), param.type().asTypeName(), repositoryName, param.name());
    }

    private CodeBlock buildDomainCallBlock(UpdateBinding update, PrefabContext context) {
        var requestParamNames = update.requestParameters().stream()
                .map(VariableManifest::name)
                .collect(java.util.stream.Collectors.toSet());
        var aggregateParamNames = java.util.stream.Stream.concat(
                        update.aggregateParameters().stream(),
                        update.parentEntityParameters().stream())
                .map(VariableManifest::name)
                .collect(java.util.stream.Collectors.toSet());
        var pathParamNames = update.pathParameters().stream()
                .map(VariableManifest::name)
                .collect(java.util.stream.Collectors.toSet());
        var args = update.parameters().stream()
                .map(p -> resolveParam(p, requestParamNames, aggregateParamNames, pathParamNames, context))
                .collect(CodeBlock.joining(", "));
        return CodeBlock.of("aggregate = aggregate.$N($L);\n", update.operationName(), args);
    }

    private static void updateWithTenantAndAudit(
            AggregateManifest manifest,
            MethodSpec.Builder method,
            String repositoryName,
            VariableManifest tenantField,
            CodeBlock aggregateFunction
    ) {
        method.addStatement("""
                        return $N.findById(id)
                                .filter(aggregate -> tenantContextProvider.currentTenantId().isEmpty()
                                        || aggregate.$N().equals(tenantContextProvider.currentTenantId().get()))$L
                                .map(aggregate -> {
                                    $L
                                    aggregate = new $T($L);
                                    return $N.save(aggregate);
                                })""",
                repositoryName,
                tenantField.name(),
                OwnerScoping.filter(manifest, "aggregate"),
                aggregateFunction,
                manifest.type().asTypeName(),
                AuditFields.updateReconstructionArgs(manifest.fields()),
                repositoryName);
    }

    private static void updateWithTenant(
            AggregateManifest manifest,
            MethodSpec.Builder method,
            String repositoryName,
            VariableManifest tenantField,
            CodeBlock aggregateFunction
    ) {
        method.addStatement("""
                        return $N.findById(id)
                                .filter(aggregate -> tenantContextProvider.currentTenantId().isEmpty()
                                        || aggregate.$N().equals(tenantContextProvider.currentTenantId().get()))$L
                                .map(aggregate -> {
                                    $L
                                    return $N.save(aggregate);
                                })""",
                repositoryName,
                tenantField.name(),
                OwnerScoping.filter(manifest, "aggregate"),
                aggregateFunction,
                repositoryName);
    }

    private static void updateWithAudit(
            AggregateManifest manifest,
            MethodSpec.Builder method,
            String repositoryName,
            CodeBlock aggregateFunction
    ) {
        method.addStatement("""
                        return $N.findById(id)$L.map(aggregate -> {
                            $L
                            aggregate = new $T($L);
                            return $N.save(aggregate);
                        })""",
                repositoryName,
                OwnerScoping.filter(manifest, "aggregate"),
                aggregateFunction,
                manifest.type().asTypeName(),
                AuditFields.updateReconstructionArgs(manifest.fields()),
                repositoryName);
    }

    private static void updateBasic(
            AggregateManifest manifest,
            MethodSpec.Builder method,
            String repositoryName,
            CodeBlock aggregateFunction
    ) {
        method.addStatement("""
                        return $N.findById(id)$L.map(aggregate -> {
                            $L
                            return $N.save(aggregate);
                        })""",
                repositoryName,
                OwnerScoping.filter(manifest, "aggregate"),
                aggregateFunction,
                repositoryName);
    }

    private CodeBlock resolveParam(
            VariableManifest parameter,
            java.util.Set<String> requestParamNames,
            java.util.Set<String> aggregateParamNames,
            java.util.Set<String> pathParamNames,
            PrefabContext context
    ) {
        if (aggregateParamNames.contains(parameter.name())) {
            return CodeBlock.of("$N", parameter.name());
        }
        if (pathParamNames.contains(parameter.name())) {
            return CodeBlock.of("$N", parameter.name());
        }
        if (!requestParamNames.contains(parameter.name())) {
            return CodeBlock.of("aggregate.$N()", parameter.name());
        }
        // Plugins convert request values the domain cannot take as-is, such as an uploaded file into a Binary
        return context.requestParameterMapper().mapRequestParameter(parameter);
    }

    MethodSpec updateMethodForPolymorphic(
            PolymorphicAggregateManifest polymorphic,
            AggregateManifest subtype,
            UpdateBinding update,
            PrefabContext context
    ) {
        var leafName = leafName(subtype.simpleName());
        var operationName = uncapitalize(leafName + capitalize(update.operationName()));
        var repositoryName = uncapitalize(polymorphic.simpleName()) + "Repository";
        var method = MethodSpec.methodBuilder(operationName)
                .addModifiers(Modifier.PUBLIC)
                .returns(ParameterizedTypeName.get(ClassName.get(Optional.class), polymorphic.className()));
        method.addParameter(String.class, "id");
        update.pathParameters().forEach(parameter -> method.addParameter(String.class, parameter.name()));
        if (!update.requestParameters().isEmpty()) {
            method.addParameter(ParameterSpec.builder(
                            ClassName.get("%s.application".formatted(polymorphic.packageName()),
                                    "%s%sRequest".formatted(leafName, capitalize(update.operationName()))), "request")
                    .addAnnotation(Valid.class)
                    .build());
        }
        method.addStatement("log.debug($S, $T.class.getSimpleName(), id)", "Updating {} with id: {}",
                polymorphic.className());
        var domainCallBlock = buildDomainCallBlock(update, context);
        var parentEntityLookups = buildParentEntityLookups(update);
        method.addStatement("""
                        return $N.findById(id).map(shape -> {
                            if (!(shape instanceof $T aggregate)) {
                                throw new $T("Expected $L but got: " + shape.getClass().getSimpleName());
                            }
                            $L
                            $L
                            return ($T) $N.save(aggregate);
                        })""",
                repositoryName,
                subtype.className(),
                IllegalStateException.class,
                leafName,
                parentEntityLookups,
                domainCallBlock,
                polymorphic.className(),
                repositoryName);
        return method.build();
    }

    private static String leafName(String simpleName) {
        var dotIndex = simpleName.lastIndexOf('.');
        return dotIndex >= 0 ? simpleName.substring(dotIndex + 1) : simpleName;
    }

    private static String topLevelName(String simpleName) {
        var dotIndex = simpleName.indexOf('.');
        return dotIndex >= 0 ? simpleName.substring(0, dotIndex) : simpleName;
    }
}
