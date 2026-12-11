package be.appify.prefab.processor.rest.autocomplete;

import be.appify.prefab.core.annotations.Owner;
import be.appify.prefab.core.annotations.TenantId;
import be.appify.prefab.core.annotations.operation.Autocomplete;
import be.appify.prefab.core.annotations.operation.MatchStrategy;
import be.appify.prefab.processor.ClassManifest;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterizedTypeName;

import javax.lang.model.element.Modifier;
import java.util.ArrayList;
import java.util.List;

import static be.appify.prefab.processor.CaseUtil.toPascalCase;
import static org.apache.commons.text.WordUtils.uncapitalize;

class AutocompleteServiceWriter {
    private static final boolean JDBC_INCLUDED = isClassIncluded("org.springframework.data.relational.core.mapping.Table");
    private static final boolean MONGO_INCLUDED = isClassIncluded("org.springframework.data.mongodb.core.MongoTemplate");

    List<MethodSpec> autocompleteMethods(ClassManifest manifest) {
        var repositoryName = uncapitalize(manifest.simpleName()) + "Repository";
        return manifest.fields().stream()
                .map(field -> field.getAnnotation(Autocomplete.class)
                        .map(annotation -> autocompleteMethods(
                                manifest,
                                field.name(),
                                repositoryName,
                                annotation.value())))
                .flatMap(java.util.Optional::stream)
                .flatMap(List::stream)
                .toList();
    }

    private List<MethodSpec> autocompleteMethods(
            ClassManifest manifest,
            String fieldName,
            String repositoryName,
            Autocomplete annotation
    ) {
        var defaultLimit = annotation.limit();
        var methodName = "autocompleteBy" + toPascalCase(fieldName);
        var returnType = ParameterizedTypeName.get(ClassName.get(List.class), ClassName.get(String.class));
        return List.of(
                MethodSpec.methodBuilder(methodName)
                        .addModifiers(Modifier.PUBLIC)
                        .addParameter(String.class, "query")
                        .returns(returnType)
                        .addStatement("return $N(query, 0, $L)", methodName, defaultLimit)
                        .build(),
                MethodSpec.methodBuilder(methodName)
                        .addModifiers(Modifier.PUBLIC)
                        .addParameter(String.class, "query")
                        .addParameter(int.class, "page")
                        .addParameter(int.class, "limit")
                        .returns(returnType)
                        .addStatement("log.debug($S, $T.class.getSimpleName(), $S)",
                                "Autocompleting {} by {}", manifest.className(), fieldName)
                        .addStatement("inputLimits.requireSearchText($S, query)", "query")
                        .addCode(denyEmptyScope(manifest))
                        .addStatement("$T offset = (long) page * limit", long.class)
                        .addStatement("return $L",
                                repositoryCall(repositoryName, methodName, annotation.matchStrategy(),
                                        scopeArguments(manifest)))
                        .build());
    }

    /** An owner that may reach no record is suggested nothing, without asking the database. */
    private static CodeBlock denyEmptyScope(ClassManifest manifest) {
        return manifest.fields().stream().anyMatch(field -> field.hasAnnotation(Owner.class))
                ? CodeBlock.of("if (ownerScope().isDenied()) {\n    return $T.of();\n}\n", List.class)
                : CodeBlock.of("");
    }

    /** The arguments that restrict the query to the current tenant and owner, in the order of the scope parameters. */
    private static String scopeArguments(ClassManifest manifest) {
        var arguments = new ArrayList<String>();
        if (manifest.fields().stream().anyMatch(field -> field.hasAnnotation(TenantId.class))) {
            arguments.add("tenantContextProvider.currentTenantId().orElse(null)");
        }
        if (manifest.fields().stream().anyMatch(field -> field.hasAnnotation(Owner.class))) {
            arguments.add("ownerScope().restrictedTo().orElse(null)");
        }
        return arguments.isEmpty() ? "" : String.join(", ", arguments) + ", ";
    }

    private String repositoryCall(String repositoryName, String methodName, MatchStrategy matchStrategy, String scope) {
        if (JDBC_INCLUDED) {
            return repositoryName + "." + methodName + "(query, " + scope + "limit, offset)";
        }
        if (MONGO_INCLUDED) {
            var regexQuery = AutocompleteRepositoryWriter.isFullText(matchStrategy)
                    ? "be.appify.prefab.core.util.TypeaheadQuery.valueRegex(query)"
                    : "query";
            return repositoryName + "." + methodName + "(" + regexQuery + ", " + scope
                    + "org.springframework.data.domain.PageRequest.of(page, limit))";
        }
        return repositoryName + "." + methodName + "(query, " + scope
                + "org.springframework.data.domain.PageRequest.of(page, limit))";
    }

    private static boolean isClassIncluded(String className) {
        try {
            Class.forName(className);
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }
}
