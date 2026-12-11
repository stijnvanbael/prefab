package be.appify.prefab.processor.rest.getlist;

import be.appify.prefab.core.annotations.operation.Filter;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.spring.data.FullTextCondition;
import be.appify.prefab.core.spring.data.RangeCondition;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.TypeManifest;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.owner.OwnerScoping;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import com.palantir.javapoet.TypeName;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.lang.model.element.Modifier;
import org.springframework.data.domain.Example;
import org.springframework.data.domain.ExampleMatcher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import static be.appify.prefab.processor.rest.getlist.GetListUtil.exampleFiltersOf;
import static be.appify.prefab.processor.rest.getlist.GetListUtil.filterPropertiesOf;
import static be.appify.prefab.processor.rest.getlist.GetListUtil.fullTextFiltersOf;
import static be.appify.prefab.processor.rest.getlist.GetListUtil.rangeFiltersOf;
import static be.appify.prefab.processor.rest.getlist.GetListUtil.textFiltersOf;
import static org.apache.commons.text.WordUtils.capitalize;
import static org.apache.commons.text.WordUtils.uncapitalize;

class GetListServiceWriter {
    private static final String REQUESTED_PAGEABLE = "requested";

    MethodSpec getListMethod(AggregateManifest manifest, GetList getList) {
        var method = MethodSpec.methodBuilder("getList")
                .addModifiers(Modifier.PUBLIC)
                .addParameter(Pageable.class, REQUESTED_PAGEABLE);
        manifest.parent().ifPresent(parent -> method.addParameter(String.class,
                uncapitalize(parent.name()) + "Id"));
        var filterProperties = filterPropertiesOf(manifest);
        filterProperties.forEach(filter ->
                method.addParameter(filterParamType(filter), filter.parameterName()));
        TypeName typeName = manifest.type().asTypeName();
        method.returns(ParameterizedTypeName.get(ClassName.get(Page.class), typeName));
        resolvePaging(method, GetListUtil.defaultSort(getList), Stream.concat(
                manifest.responseFields().stream().map(VariableManifest::name),
                GetListUtil.searchSortProperties(manifest).stream()).toList());
        textFiltersOf(filterProperties).forEach(filter -> method.addStatement(
                "inputLimits.requireSearchText($S, $N)", filter.parameterName(), filter.parameterName()));
        var tenantField = manifest.tenantIdField();
        if (!filterProperties.isEmpty()) {
            if (tenantField.isEmpty()) {
                logWithFilters(manifest, method, filterProperties);
            } else {
                method.addStatement("log.debug($S, $T.class.getSimpleName())", "Getting {}",
                        manifest.className());
            }
        } else {
            method.addStatement("log.debug($S, $T.class.getSimpleName())", "Getting {}", manifest.className());
        }
        var repositoryName = uncapitalize(manifest.simpleName()) + "Repository";
        method.addCode(OwnerScoping.denyEmptyScope(manifest));
        var scope = ScopeFields.of(manifest);
        if (!rangeFiltersOf(filterProperties).isEmpty() || !fullTextFiltersOf(filterProperties).isEmpty()) {
            findWithExecutor(manifest, method, filterProperties, scope);
        } else if (manifest.ownerField().isPresent()) {
            findWithScope(manifest, method, repositoryName, filterProperties, scope);
        } else if (tenantField.isPresent()) {
            findWithTenant(manifest, method, repositoryName, filterProperties, tenantField.get());
        } else if (filterProperties.isEmpty()) {
            method.addStatement("return $N.find$N($L)",
                    repositoryName,
                    manifest.parent().map(parent -> "By" + capitalize(parent.name())).orElse("All"),
                    manifest.parent().map(parent -> parent.name() + "Id, ").orElse("") + "pageable");
        } else {
            findWithFilters(manifest, method, repositoryName, filterProperties);
        }
        return method.build();
    }

    private void findWithExecutor(
            AggregateManifest manifest,
            MethodSpec.Builder method,
            List<GetListUtil.FilterManifest> filters,
            ScopeFields scope
    ) {
        var exampleFilters = exampleFiltersOf(filters);
        var fields = scope.isEmpty()
                ? fields(manifest, exampleFilters)
                : fieldsWithScope(manifest, exampleFilters, scope);
        var ignorePaths = ignorePathsExcluding(manifest, exampleFilters, scope.names());
        var fullText = fullTextFiltersOf(filters).stream().findFirst();
        method.addStatement("""
                        return $N.findAll(
                            $T.of(new $T($L),
                                $T.matchingAll()
                                    $L
                                    $L
                                    $L
                                    $L),
                            $L,
                            pageable)""",
                fullText.isPresent() ? "fullTextQueryExecutor" : "rangeQueryExecutor",
                Example.class,
                manifest.className(),
                fields,
                ExampleMatcher.class,
                ignorePaths,
                filterMatchers(exampleFilters),
                scopeMatchers(scope),
                parentMatcher(manifest),
                fullText.map(filter -> CodeBlock.of("$L, $L", fullTextCondition(filter),
                                rangeConditions(rangeFiltersOf(filters))))
                        .orElseGet(() -> rangeConditions(rangeFiltersOf(filters))));
    }

    private static CodeBlock fullTextCondition(GetListUtil.FilterManifest filter) {
        var condition = exactFullTextCondition(filter);
        var typeahead = filter.typeahead() ? CodeBlock.of("$L.withTypeahead()", condition) : condition;
        return filter.language().isBlank() ? typeahead : CodeBlock.of("$L.withLanguage($S)", typeahead, filter.language());
    }

    private static CodeBlock exactFullTextCondition(GetListUtil.FilterManifest filter) {
        var properties = filter.searchedProperties().stream().map(property -> CodeBlock.of("$S", property))
                .collect(CodeBlock.joining(", "));
        var weights = filter.weights().entrySet().stream()
                .filter(entry -> entry.getValue() != Filter.Weight.D)
                .map(entry -> CodeBlock.of("$S, $T.$N", entry.getKey(), Filter.Weight.class, entry.getValue().name()))
                .collect(CodeBlock.joining(", "));
        if (!weights.isEmpty()) {
            return CodeBlock.of("new $T($T.of($L), $N, $L, $L, $T.of($L))",
                    FullTextCondition.class, List.class, properties, filter.parameterName(), filter.fuzzy(),
                    filter.fuzzy() ? filter.similarityThreshold() : FullTextCondition.DEFAULT_SIMILARITY_THRESHOLD,
                    Map.class, weights);
        }
        if (filter.fuzzy()) {
            return CodeBlock.of("new $T($T.of($L), $N, true, $L)",
                    FullTextCondition.class, List.class, properties, filter.parameterName(),
                    filter.similarityThreshold());
        }
        return CodeBlock.of("new $T($T.of($L), $N)",
                FullTextCondition.class, List.class, properties, filter.parameterName());
    }

    private static CodeBlock rangeConditions(List<GetListUtil.FilterManifest> ranges) {
        return CodeBlock.of("$T.of($L)", List.class, ranges.stream()
                .map(range -> CodeBlock.of("new $T($S, $T.$N, $N)",
                        RangeCondition.class,
                        range.field().name(),
                        Filter.Operator.class,
                        range.operator().name(),
                        range.parameterName()))
                .collect(CodeBlock.joining(", ")));
    }

    private void findWithScope(
            AggregateManifest manifest,
            MethodSpec.Builder method,
            String repositoryName,
            List<GetListUtil.FilterManifest> filters,
            ScopeFields scope
    ) {
        method.addStatement("""
                        return $N.findAll(
                            $T.of(new $T($L),
                                $T.matchingAll()
                                    $L
                                    $L
                                    $L
                                    $L),
                                pageable)""",
                repositoryName,
                Example.class,
                manifest.className(),
                fieldsWithScope(manifest, filters, scope),
                ExampleMatcher.class,
                ignorePathsExcluding(manifest, filters, scope.names()),
                filterMatchers(filters),
                scopeMatchers(scope),
                parentMatcher(manifest));
    }

    private void findWithTenant(
            AggregateManifest manifest,
            MethodSpec.Builder method,
            String repositoryName,
            List<GetListUtil.FilterManifest> filters,
            VariableManifest tenantField
    ) {
        if (filters.isEmpty()) {
            findWithTenantOnly(manifest, method, repositoryName, tenantField);
        } else {
            findWithTenantAndFilters(manifest, method, repositoryName, filters, tenantField);
        }
    }

    private void findWithTenantOnly(
            AggregateManifest manifest,
            MethodSpec.Builder method,
            String repositoryName,
            VariableManifest tenantField
    ) {
        method.addStatement("var tenantId = tenantContextProvider.currentTenantId()");
        method.addStatement("""
                        return tenantId.isPresent()
                            ? $N.findBy$N(tenantId.get(), pageable)
                            : $N.find$N($L)""",
                repositoryName,
                capitalize(tenantField.name()),
                repositoryName,
                manifest.parent().map(parent -> "By" + capitalize(parent.name())).orElse("All"),
                manifest.parent().map(parent -> parent.name() + "Id, ").orElse("") + "pageable");
    }

    private void findWithTenantAndFilters(
            AggregateManifest manifest,
            MethodSpec.Builder method,
            String repositoryName,
            List<GetListUtil.FilterManifest> filters,
            VariableManifest tenantField
    ) {
        method.addStatement("""
                        return $N.findAll(
                            $T.of(new $T($L),
                                $T.matchingAll()
                                    $L
                                    $L
                                    $L
                                    $L),
                                pageable)""",
                repositoryName,
                Example.class,
                manifest.className(),
                fieldsWithScope(manifest, filters, ScopeFields.tenant(tenantField)),
                ExampleMatcher.class,
                ignorePathsExcluding(manifest, filters, Set.of(tenantField.name())),
                filterMatchers(filters),
                scopeMatchers(ScopeFields.tenant(tenantField)),
                parentMatcher(manifest));
    }

    private void findWithFilters(
            AggregateManifest manifest,
            MethodSpec.Builder method,
            String repositoryName,
            List<GetListUtil.FilterManifest> filters
    ) {
        method.addStatement("""
                        return $N.findAll(
                            $T.of(new $T($L),
                                $T.matchingAll()
                                    $L
                                    $L
                                    $L),
                                pageable)""",
                repositoryName,
                Example.class,
                manifest.className(),
                fields(manifest, filters),
                ExampleMatcher.class,
                ignorePaths(manifest, filters),
                filterMatchers(filters),
                parentMatcher(manifest)
        );
    }

    private CodeBlock fields(AggregateManifest manifest, List<GetListUtil.FilterManifest> filters) {
        return manifest.fields().stream()
                .map(field -> filters.stream()
                        .anyMatch(property -> property.field().name().equals(field.name()))
                        ? filterField(field)
                        : parentField(manifest, field))
                .collect(CodeBlock.joining(", "));
    }

    private CodeBlock fieldsWithScope(
            AggregateManifest manifest,
            List<GetListUtil.FilterManifest> filters,
            ScopeFields scope
    ) {
        return manifest.fields().stream()
                .map(field -> {
                    if (scope.values().containsKey(field.name())) {
                        return scope.values().get(field.name());
                    }
                    if (filters.stream().anyMatch(f -> f.field().name().equals(field.name()))) {
                        return filterField(field);
                    }
                    return parentField(manifest, field);
                })
                .collect(CodeBlock.joining(", "));
    }

    private static CodeBlock filterField(VariableManifest field) {
        return field.type().isSingleValueType()
                ? CodeBlock.of("$N != null ? new $T($N) : null",
                field.name(), field.type().asTypeName(), field.name())
                : CodeBlock.of(field.name());
    }

    MethodSpec getListByQueryMethod(AggregateManifest manifest) {
        var queryType = GetListQueryWriter.queryType(manifest);
        var method = MethodSpec.methodBuilder("getList")
                .addModifiers(Modifier.PUBLIC)
                .addParameter(queryType, "query")
                .returns(ParameterizedTypeName.get(ClassName.get(Page.class), manifest.type().asTypeName()));
        method.addStatement("var pageable = $T.of(query.page(), query.pageSize(), query.sort().orElse($T.unsorted()))",
                PageRequest.class, Sort.class);
        var arguments = Stream.concat(
                        manifest.parent().stream().map(parent -> CodeBlock.of(
                                "query.$N().orElseThrow(() -> new $T($S))",
                                GetListQueryWriter.parentIdName(manifest),
                                IllegalArgumentException.class,
                                "%s is required".formatted(GetListQueryWriter.parentIdName(manifest)))),
                        filterPropertiesOf(manifest).stream()
                                .map(filter -> CodeBlock.of("query.$N().orElse(null)", filter.parameterName())))
                .collect(CodeBlock.joining(", "));
        method.addStatement(arguments.isEmpty()
                ? CodeBlock.of("return getList(pageable)")
                : CodeBlock.of("return getList(pageable, $L)", arguments));
        return method.build();
    }

    /**
     * Applies the rules of a list operation to the requested paging: the order of a result reveals the values it is
     * ordered by, so a client may only sort by a field that is part of the response; an empty sort becomes the default
     * sort of the operation; and the page size is capped. The rules sit in the service, so they hold for every
     * frontend.
     */
    private static void resolvePaging(
            MethodSpec.Builder method,
            CodeBlock defaultSort,
            List<String> sortableProperties
    ) {
        method.addStatement("var pageable = listPaging.resolve($N, $L, $T.of($L))", REQUESTED_PAGEABLE, defaultSort,
                Set.class, sortableProperties.stream().distinct().sorted()
                        .map(name -> CodeBlock.of("$S", name)).collect(CodeBlock.joining(", ")));
    }

    static TypeName filterParamType(GetListUtil.FilterManifest filter) {
        var field = filter.field();
        if (filter.isRange()) {
            return field.type().asBoxed().asTypeName();
        }
        return field.type().isSingleValueType()
                ? field.type().fields().getFirst().type().asBoxed().asTypeName()
                : field.type().asBoxed().asTypeName();
    }

    private CodeBlock parentField(AggregateManifest manifest, VariableManifest field) {
        return manifest.parent().filter(parent -> parent.name().equals(field.name()))
                .map(parent -> CodeBlock.of("$NId != null ? new $T($NId) : null",
                        uncapitalize(parent.name()), parent.type().asTypeName(), uncapitalize(parent.name())))
                .orElse(defaultValueForType(field.type()));
    }

    private static CodeBlock ignorePaths(AggregateManifest manifest, List<GetListUtil.FilterManifest> filters) {
        return ignorePathsExcluding(manifest, filters, Set.of());
    }

    private static CodeBlock ignorePathsExcluding(
            AggregateManifest manifest,
            List<GetListUtil.FilterManifest> filters,
            Set<String> excludedFieldNames
    ) {
        return CodeBlock.of(".withIgnorePaths($L)", manifest.fields().stream()
                .filter(field -> isFiltered(manifest, filters, field)
                        && !excludedFieldNames.contains(field.name()))
                .map(field -> "\"" + field.name() + "\"")
                .collect(Collectors.joining(", ")));
    }

    private CodeBlock filterMatchers(List<GetListUtil.FilterManifest> filters) {
        return filters.stream()
                .map(property -> CodeBlock.of(".withMatcher($S, $T.$N().$L())",
                        property.field().name(),
                        ExampleMatcher.GenericPropertyMatchers.class,
                        property.ignoreCase() ? "ignoreCase" : "caseSensitive",
                        matcherMethod(property.operator())))
                .collect(CodeBlock.joining("\n"));
    }

    private static CodeBlock scopeMatchers(ScopeFields scope) {
        return scope.names().stream()
                .sorted()
                .map(name -> CodeBlock.of(".withMatcher($S, $T.caseSensitive().exact())",
                        name,
                        ExampleMatcher.GenericPropertyMatchers.class))
                .collect(CodeBlock.joining("\n"));
    }

    private static CodeBlock parentMatcher(AggregateManifest manifest) {
        return manifest.parent().map(parent -> CodeBlock.of(".withMatcher($S, $T.caseSensitive().exact())",
                        parent.name(),
                        ExampleMatcher.GenericPropertyMatchers.class))
                .orElse(CodeBlock.of(""));
    }

    private String matcherMethod(Filter.Operator operator) {
        return switch (operator) {
            case EQUAL -> "exact";
            case CONTAINS -> "contains";
            case STARTS_WITH -> "startsWith";
            case ENDS_WITH -> "endsWith";
            case MATCHES_REGEX -> "regex";
            case GREATER_THAN, GREATER_THAN_OR_EQUAL, LESS_THAN, LESS_THAN_OR_EQUAL, FULL_TEXT ->
                    throw new IllegalArgumentException("Operator %s has no example matcher".formatted(operator));
        };
    }

    private static boolean isFiltered(
            AggregateManifest manifest,
            List<GetListUtil.FilterManifest> filters,
            VariableManifest field
    ) {
        return filters.stream().noneMatch(filter -> filter.field().name().equals(field.name()))
                && manifest.parent().stream().noneMatch(parent -> parent.name().equals(field.name()));
    }

    private static void logWithFilters(
            AggregateManifest manifest,
            MethodSpec.Builder method,
            List<GetListUtil.FilterManifest> filters
    ) {
        var filterFieldNames = filters.stream()
                .map(GetListUtil.FilterManifest::parameterName)
                .toList();
        method.addStatement("log.debug($S, $T.class.getSimpleName(), $L)",
                "Getting %s by %s".formatted(
                        manifest.plural(),
                        filterFieldNames.stream()
                                .map("%s: {}"::formatted)
                                .collect(Collectors.joining(", "))),
                manifest.className(),
                String.join(", ", filterFieldNames));
    }

    private CodeBlock defaultValueForType(TypeManifest type) {
        if (!type.isStandardType()) {
            return CodeBlock.of("null");
        }
        return switch (type.simpleName()) {
            case "boolean" -> CodeBlock.of("false");
            case "byte", "short", "int", "long", "float", "double", "char" -> CodeBlock.of("0");
            default -> CodeBlock.of("null");
        };
    }

    MethodSpec getListMethod(PolymorphicAggregateManifest manifest, GetList getList) {
        TypeName typeName = manifest.type().asTypeName();
        var repositoryName = uncapitalize(manifest.simpleName()) + "Repository";
        var method = MethodSpec.methodBuilder("getList")
                .addModifiers(Modifier.PUBLIC)
                .returns(ParameterizedTypeName.get(ClassName.get(Page.class), typeName));
        manifest.parent().ifPresent(parent ->
                method.addParameter(String.class, uncapitalize(parent.name()) + "Id"));
        method.addParameter(Pageable.class, REQUESTED_PAGEABLE);
        resolvePaging(method, GetListUtil.defaultSort(getList),
                manifest.subtypes().stream().flatMap(subtype -> subtype.responseFields().stream())
                        .map(VariableManifest::name).toList());
        method.addStatement("log.debug($S)", "Getting " + manifest.plural());
        manifest.parent().ifPresentOrElse(
                parent -> method.addStatement("return $N.findBy$N($NId, pageable)",
                        repositoryName, capitalize(parent.name()), uncapitalize(parent.name())),
                () -> method.addStatement("return $N.findAll(pageable)", repositoryName));
        return method.build();
    }
}
