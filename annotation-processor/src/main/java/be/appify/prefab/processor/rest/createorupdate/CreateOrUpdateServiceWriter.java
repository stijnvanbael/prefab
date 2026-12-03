package be.appify.prefab.processor.rest.createorupdate;

import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.problem.NotFoundException;
import be.appify.prefab.core.service.Reference;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.audit.AuditFields;
import be.appify.prefab.processor.operation.CreateOrUpdateBinding;
import be.appify.prefab.processor.rest.PathVariables;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import be.appify.prefab.processor.rest.create.CreateServiceWriter;
import be.appify.prefab.processor.rest.update.UpdateManifest;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.Set;
import java.util.HashSet;
import java.util.stream.Collectors;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;

import static org.apache.commons.text.WordUtils.uncapitalize;

class CreateOrUpdateServiceWriter {

    MethodSpec createOrUpdateMethod(
            AggregateManifest manifest,
            CreateOrUpdateManifest createOrUpdate,
            PrefabContext context
    ) {
        var endpoint = RestEndpointSettings.resolve(createOrUpdate.createConstructor(), Create.class);
        var pathVarNames = new HashSet<>(PathVariables.extractFrom(endpoint.path()));
        var lookupVar = createOrUpdate.lookupVariable();
        pathVarNames.add(lookupVar);
        var update = createOrUpdate.updateManifest();
        var repositoryName = uncapitalize(manifest.simpleName()) + "Repository";

        var params = createOrUpdate.createConstructor().getParameters().stream()
                .map(p -> VariableManifest.of(p, context.processingEnvironment()))
                .toList();
        var parentName = CreateServiceWriter.parentFieldName(manifest);
        var bodyParams = params.stream()
                .filter(p -> !pathVarNames.contains(p.name()))
                .filter(p -> parentName.map(name -> !name.equals(p.name())).orElse(true))
                .toList();

        var method = MethodSpec.methodBuilder("create")
                .addModifiers(Modifier.PUBLIC)
                .returns(String.class);
        parentName.ifPresent(name -> method.addParameter(String.class, name + "Id"));
        method.addParameter(String.class, lookupVar);

        CreateOrUpdateBinding.additionalKeys(createOrUpdate.createConstructor(), update.element(), parentName)
                .forEach(name -> method.addParameter(String.class, name));

        if (!bodyParams.isEmpty()) {
            var requestType = ClassName.get(
                    "%s.application".formatted(manifest.packageName()),
                    "Create%sRequest".formatted(manifest.simpleName()));
            method.addParameter(ParameterSpec.builder(requestType, "request")
                    .addAnnotation(Valid.class)
                    .build());
        }

        method.addStatement("log.debug($S, $T.class.getSimpleName(), $N)",
                "Creating or updating {} with id: {}", manifest.className(), lookupVar);

        var createArgs = buildCreateArgs(params, pathVarNames, parentName, context);
        var updatePathVars = new HashSet<>(pathVarNames);
        update.pathParameters().stream().map(VariableManifest::name).forEach(updatePathVars::add);
        var updateDomainCall = buildUpdateDomainCall(update, bodyParams, updatePathVars, lookupVar);
        var idFieldOpt = manifest.idField();
        var idName = idFieldOpt.map(VariableManifest::name).orElse("id");
        var idSuffix = idFieldOpt.filter(f -> f.type().isSingleValueType())
                .map(f -> ".%s()".formatted(f.type().singleValueAccessor()))
                .orElse("");

        addCreateOrUpdateStatement(method, manifest, repositoryName, lookupVar, update,
                createArgs, updateDomainCall, idName, idSuffix, bodyParams.isEmpty());

        return method.build();
    }

    private void addCreateOrUpdateStatement(
            MethodSpec.Builder method,
            AggregateManifest manifest,
            String repositoryName,
            String lookupVar,
            UpdateManifest update,
            CodeBlock createArgs,
            CodeBlock updateDomainCall,
            String idName,
            String idSuffix,
            boolean noBodyParams
    ) {
        var hasAudit = AuditFields.hasAuditFields(manifest);

        if (hasAudit) {
            addCreateOrUpdateWithAudit(method, manifest, repositoryName, lookupVar, update,
                    createArgs, updateDomainCall, idName, idSuffix, noBodyParams);
        } else {
            addCreateOrUpdateBasic(method, repositoryName, lookupVar, createArgs,
                    updateDomainCall, idName, idSuffix, noBodyParams, manifest);
        }
    }

    private void addCreateOrUpdateBasic(
            MethodSpec.Builder method,
            String repositoryName,
            String lookupVar,
            CodeBlock createArgs,
            CodeBlock updateDomainCall,
            String idName,
            String idSuffix,
            boolean noBodyParams,
            AggregateManifest manifest
    ) {
        var saveAndReturn = updateReturnBlock(manifest, repositoryName, idName, idSuffix);
        method.addStatement("""
                        return $N.findById($N)
                                .map(aggregate -> {
                                    $L
                                    $L
                                    $L
                                    $L
                                })
                                .orElseGet(() -> {
                                    var aggregate = new $T($L);
                                    $L
                                    $L
                                })""",
                repositoryName, lookupVar,
                tenantCheck(manifest, lookupVar),
                parentCheck(manifest, lookupVar),
                updateDomainCall,
                saveAndReturn,
                manifest.type().asTypeName(), createArgs,
                applyTenant(manifest),
                saveAndReturn);
    }

    private void addCreateOrUpdateWithAudit(
            MethodSpec.Builder method,
            AggregateManifest manifest,
            String repositoryName,
            String lookupVar,
            UpdateManifest update,
            CodeBlock createArgs,
            CodeBlock updateDomainCall,
            String idName,
            String idSuffix,
            boolean noBodyParams
    ) {
        var saveAndReturn = updateReturnBlock(manifest, repositoryName, idName, idSuffix);
        var createSaveAndReturn = createReturnBlock(manifest, repositoryName, idName, idSuffix);
        method.addStatement("""
                        return $N.findById($N)
                                .map(aggregate -> {
                                    $L
                                    $L
                                    $L
                                    aggregate = new $T($L);
                                    $L
                                })
                                .orElseGet(() -> {
                                    var aggregate = new $T($L);
                                    $L
                                    var auditTimestamp = $T.now();
                                    aggregate = new $T($L);
                                    $L
                                })""",
                repositoryName, lookupVar,
                tenantCheck(manifest, lookupVar),
                parentCheck(manifest, lookupVar),
                updateDomainCall,
                manifest.type().asTypeName(),
                AuditFields.updateReconstructionArgs(manifest.fields()),
                saveAndReturn,
                manifest.type().asTypeName(), createArgs,
                applyTenant(manifest),
                Instant.class,
                manifest.type().asTypeName(),
                AuditFields.createReconstructionArgs(manifest.fields()),
                createSaveAndReturn);
    }

    private static CodeBlock tenantCheck(AggregateManifest manifest, String lookupVar) {
        return manifest.tenantIdField()
                .map(tenant -> CodeBlock.of("""
                        if (tenantContextProvider.currentTenantId() != null
                                && !tenantContextProvider.currentTenantId().equals(aggregate.$N())) {
                            throw new $T($S + $N);
                        }
                        """, tenant.name(), NotFoundException.class, manifest.simpleName() + " with id ", lookupVar))
                .orElseGet(() -> CodeBlock.of(""));
    }

    private static CodeBlock parentCheck(AggregateManifest manifest, String lookupVar) {
        return CreateServiceWriter.parentFieldName(manifest)
                .map(name -> CodeBlock.of("""
                        if (!$N.equals(aggregate.$N().id())) {
                            throw new $T($S + $N);
                        }
                        """, name + "Id", name, NotFoundException.class, manifest.simpleName() + " with id ", lookupVar))
                .orElseGet(() -> CodeBlock.of(""));
    }

    private static CodeBlock applyTenant(AggregateManifest manifest) {
        return manifest.tenantIdField()
                .map(tenant -> CodeBlock.of("aggregate = new $T($L);\n", manifest.type().asTypeName(),
                        manifest.fields().stream()
                                .map(field -> field.name().equals(tenant.name())
                                        ? CodeBlock.of("tenantContextProvider.currentTenantId()")
                                        : CodeBlock.of("aggregate.$N()", field.name()))
                                .collect(CodeBlock.joining(", "))))
                .orElseGet(() -> CodeBlock.of(""));
    }

    private static CodeBlock updateReturnBlock(
            AggregateManifest manifest,
            String repositoryName,
            String idName,
            String idSuffix
    ) {
        return CodeBlock.of("var saved = $N.save(aggregate);\nreturn saved.$N()$L;\n",
                repositoryName, idName, idSuffix);
    }

    private static CodeBlock createReturnBlock(
            AggregateManifest manifest,
            String repositoryName,
            String idName,
            String idSuffix
    ) {
        return CodeBlock.of("var saved = $N.save(aggregate);\nreturn saved.$N()$L;\n",
                repositoryName, idName, idSuffix);
    }

    private CodeBlock buildCreateArgs(
            java.util.List<VariableManifest> params,
            Set<String> pathVarNames,
            java.util.Optional<String> parentName,
            PrefabContext context
    ) {
        return params.stream()
                .map(param -> {
                    if (parentName.map(name -> name.equals(param.name())).orElse(false)) {
                        return CodeBlock.of("new $T<>($N)", Reference.class, param.name() + "Id");
                    }
                    if (pathVarNames.contains(param.name())) {
                        return keyArgument(param, param.name());
                    }
                    return context.requestParameterMapper().mapRequestParameter(param);
                })
                .collect(CodeBlock.joining(", "));
    }

    private CodeBlock buildUpdateDomainCall(
            UpdateManifest update,
            java.util.List<VariableManifest> bodyParams,
            Set<String> pathVarNames,
            String lookupVar
    ) {
        var bodyParamNames = bodyParams.stream()
                .map(VariableManifest::name)
                .collect(Collectors.toSet());
        var args = update.parameters().stream()
                .map(p -> {
                    if (pathVarNames.contains(p.name())) {
                        return keyArgument(p, p.name());
                    }
                    if (p.name().equals("id")) {
                        return keyArgument(p, lookupVar);
                    }
                    if (bodyParamNames.contains(p.name())) {
                        return fromRequest(p);
                    }
                    return CodeBlock.of("aggregate.$N()", p.name());
                })
                .collect(CodeBlock.joining(", "));

        if (update.stateful()) {
            return CodeBlock.of("aggregate.$N($L);\n", update.operationName(), args);
        }
        return CodeBlock.of("aggregate = aggregate.$N($L);\n", update.operationName(), args);
    }

    private CodeBlock fromRequest(VariableManifest parameter) {
        if (parameter.type().isSingleValueType()) {
            return CodeBlock.of("request.$N() != null ? new $T(request.$N()) : null",
                    parameter.name(), parameter.type().asTypeName(), parameter.name());
        }
        return CodeBlock.of("request.$N()", parameter.name());
    }

    private static CodeBlock keyArgument(VariableManifest parameter, String variable) {
        return parameter.type().isSingleValueType()
                ? CodeBlock.of("new $T($N)", parameter.type().asTypeName(), variable)
                : CodeBlock.of("$N", variable);
    }
}
