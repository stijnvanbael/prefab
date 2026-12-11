package be.appify.prefab.processor.rest.autocomplete;

import be.appify.prefab.core.annotations.operation.Autocomplete;
import be.appify.prefab.core.annotations.operation.AutocompleteQuery;
import be.appify.prefab.core.annotations.operation.Filter.Weight;
import be.appify.prefab.core.annotations.operation.MatchStrategy;
import be.appify.prefab.core.annotations.operation.ScanMode;
import be.appify.prefab.core.util.InitialsExpression;
import be.appify.prefab.core.util.TsVectorExpression;
import be.appify.prefab.processor.ClassManifest;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.query.Param;

import javax.lang.model.element.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static be.appify.prefab.processor.CaseUtil.toPascalCase;
import static be.appify.prefab.processor.CaseUtil.toSnakeCase;

class AutocompleteRepositoryWriter {

    private static final boolean JDBC_INCLUDED = isClassIncluded("org.springframework.data.relational.core.mapping.Table");
    private static final boolean MONGO_INCLUDED = isClassIncluded("org.springframework.data.mongodb.core.MongoTemplate");

    List<MethodSpec> autocompleteMethods(ClassManifest manifest) {
        var tableName = toSnakeCase(manifest.simpleName());
        var scope = AutocompleteScope.of(manifest);
        return manifest.fields().stream()
                .map(field -> field.getAnnotation(Autocomplete.class)
                        .map(annotation -> autocompleteMethod(
                                field.name(),
                                tableName,
                                annotation.value().scanMode(),
                                annotation.value().matchStrategy(),
                                scope)))
                .flatMap(java.util.Optional::stream)
                .toList();
    }

    static MethodSpec autocompleteJdbcMethod(String fieldName, String tableName, ScanMode scanMode, MatchStrategy matchStrategy) {
        return autocompleteJdbcMethod(fieldName, tableName, scanMode, matchStrategy, new AutocompleteScope(List.of()));
    }

    static MethodSpec autocompleteMongoMethod(String fieldName, ScanMode scanMode, MatchStrategy matchStrategy) {
        return autocompleteMongoMethod(fieldName, scanMode, matchStrategy, new AutocompleteScope(List.of()));
    }

    static MethodSpec autocompleteJdbcMethod(
            String fieldName,
            String tableName,
            ScanMode scanMode,
            MatchStrategy matchStrategy,
            AutocompleteScope scope
    ) {
        var methodName = methodNameFor(fieldName);
        var columnName = quoted(toSnakeCase(fieldName));
        var table = quoted(tableName);
        var whereClause = buildJdbcWhereClause(columnName, scanMode, matchStrategy);
        var sql = "SELECT DISTINCT " + columnName + " FROM " + table + " WHERE " + whereClause
                + scope.jdbcConditions()
                + " ORDER BY " + columnName
                + " LIMIT :limit OFFSET :offset";

        var method = MethodSpec.methodBuilder(methodName)
                .addModifiers(Modifier.PUBLIC, Modifier.ABSTRACT)
                .addAnnotation(metadata(fieldName, scanMode, matchStrategy, scope))
                .addAnnotation(AnnotationSpec.builder(
                                ClassName.get("org.springframework.data.jdbc.repository.query", "Query"))
                        .addMember("value", "$S", sql)
                        .build())
                .addParameter(com.palantir.javapoet.ParameterSpec.builder(String.class, "query")
                        .addAnnotation(AnnotationSpec.builder(Param.class)
                                .addMember("value", "$S", "query")
                                .build())
                        .build());
        scope.parameterNames().forEach(name -> method.addParameter(
                com.palantir.javapoet.ParameterSpec.builder(String.class, name)
                        .addAnnotation(AnnotationSpec.builder(Param.class).addMember("value", "$S", name).build())
                        .build()));
        return method
                .addParameter(com.palantir.javapoet.ParameterSpec.builder(int.class, "limit")
                        .addAnnotation(AnnotationSpec.builder(Param.class)
                                .addMember("value", "$S", "limit")
                                .build())
                        .build())
                .addParameter(com.palantir.javapoet.ParameterSpec.builder(long.class, "offset")
                        .addAnnotation(AnnotationSpec.builder(Param.class)
                                .addMember("value", "$S", "offset")
                                .build())
                        .build())
                .returns(ParameterizedTypeName.get(List.class, String.class))
                .build();
    }

    static MethodSpec autocompleteMongoMethod(
            String fieldName,
            ScanMode scanMode,
            MatchStrategy matchStrategy,
            AutocompleteScope scope
    ) {
        var methodName = methodNameFor(fieldName);
        var stages = new ArrayList<String>();
        stages.add(buildMongoMatchStage(fieldName, scanMode, matchStrategy));
        stages.addAll(scope.mongoStages());
        stages.add("{ '$group': { '_id': '$" + fieldName + "' } }");
        stages.add("{ '$sort': { '_id': 1 } }");
        var pipeline = stages.stream()
                .map(stage -> com.palantir.javapoet.CodeBlock.of("$S", stage))
                .collect(com.palantir.javapoet.CodeBlock.joining(", "));

        var method = MethodSpec.methodBuilder(methodName)
                .addModifiers(Modifier.PUBLIC, Modifier.ABSTRACT)
                .addAnnotation(metadata(fieldName, scanMode, matchStrategy, scope))
                .addAnnotation(AnnotationSpec.builder(
                                ClassName.get("org.springframework.data.mongodb.repository", "Aggregation"))
                        .addMember("pipeline", "{$L}", pipeline)
                        .build())
                .addParameter(String.class, "query");
        scope.parameterNames().forEach(name -> method.addParameter(String.class, name));
        return method
                .addParameter(Pageable.class, "pageable")
                .returns(ParameterizedTypeName.get(List.class, String.class))
                .build();
    }

    // The runtime copy of the @Autocomplete settings, which have source retention, for backends that cannot run the query
    private static AnnotationSpec metadata(
            String fieldName,
            ScanMode scanMode,
            MatchStrategy matchStrategy,
            AutocompleteScope scope
    ) {
        var metadata = AnnotationSpec.builder(AutocompleteQuery.class)
                .addMember("property", "$S", fieldName)
                .addMember("scanMode", "$T.$L", ScanMode.class, scanMode.name())
                .addMember("matchStrategy", "$T.$L", MatchStrategy.class, matchStrategy.name());
        if (!scope.isEmpty()) {
            metadata.addMember("scope", "{$L}", scope.properties().stream()
                    .map(property -> com.palantir.javapoet.CodeBlock.of("$S", property))
                    .collect(com.palantir.javapoet.CodeBlock.joining(", ")));
        }
        return metadata.build();
    }

    // --- query shape builders ---

    private static String buildJdbcWhereClause(String columnName, ScanMode scanMode, MatchStrategy matchStrategy) {
        return switch (matchStrategy) {
            case EXACT -> columnName + " LIKE " + concatJdbc(scanMode);
            case IGNORE_CASE -> "LOWER(" + columnName + ") LIKE LOWER(" + concatJdbc(scanMode) + ")";
            // FUZZY: <% operator (word similarity) for PREFIX — true when the query is similar to a
            // contiguous word/prefix of the column value, so "foo" matches "foebar" but not "barfoo".
            // similarity() for CONTAINS — whole-string fuzzy match regardless of position.
            // Both sides lowercased for case-insensitive comparison.
            case FUZZY -> scanMode == ScanMode.PREFIX
                    ? "LOWER(:query) <% LOWER(" + columnName + ")"
                    : "similarity(LOWER(" + columnName + "), LOWER(:query)) > 0.3";
            case FULL_TEXT -> fullTextJdbc(columnName, false);
            case FULL_TEXT_FUZZY -> fullTextJdbc(columnName, true);
        };
    }

    // The query is reduced to alphanumeric words that are all matched as prefix, so it cannot break the tsquery. A
    // single word also matches the initials of the value, and a fuzzy match requires every word to be similar or a prefix.
    private static String fullTextJdbc(String columnName, boolean fuzzy) {
        var column = unquoted(columnName);
        var words = "btrim(regexp_replace(:query, '[^[:alnum:]]+', ' ', 'g'))";
        var vector = TsVectorExpression.of("simple", Map.of(column, Weight.D));
        var alternatives = new ArrayList<String>();
        alternatives.add(words + " = ''");
        alternatives.add(vector + " @@ to_tsquery('simple', regexp_replace(" + words
                + ", '\\s+', ':* & ', 'g') || ':*')");
        alternatives.add("(" + words + " NOT LIKE '% %' AND length(" + words + ") >= 2 AND "
                + InitialsExpression.of(column) + " LIKE lower(regexp_replace(:query, '[^[:alnum:]]+', '', 'g')) || '%')");
        if (fuzzy) {
            alternatives.add("NOT EXISTS (SELECT 1 FROM regexp_split_to_table(" + words + ", ' ') AS word"
                    + " WHERE NOT (word_similarity(word, " + columnName + ") >= 0.3"
                    + " OR " + vector + " @@ to_tsquery('simple', word || ':*')))");
        }
        return "(" + String.join(" OR ", alternatives) + ")";
    }

    static boolean isFullText(MatchStrategy matchStrategy) {
        return matchStrategy == MatchStrategy.FULL_TEXT || matchStrategy == MatchStrategy.FULL_TEXT_FUZZY;
    }

    private static String concatJdbc(ScanMode scanMode) {
        return switch (scanMode) {
            case PREFIX -> "CONCAT(:query, '%')";
            case CONTAINS -> "CONCAT('%', :query, '%')";
        };
    }

    private static String buildMongoMatchStage(String fieldName, ScanMode scanMode, MatchStrategy matchStrategy) {
        // The service turns the query of a full-text strategy into a complete regular expression
        var pattern = isFullText(matchStrategy) ? "?0" : switch (scanMode) {
            case PREFIX -> "^?0";
            case CONTAINS -> "?0";
        };
        // MongoDB has no native fuzzy support; FUZZY falls back to case-insensitive regex
        var options = (matchStrategy == MatchStrategy.EXACT) ? "" : ", '$options': 'i'";
        return "{ '$match': { '" + fieldName + "': { '$regex': '" + pattern + "'" + options + " } } }";
    }

    // --- delegation ---

    private MethodSpec autocompleteMethod(
            String fieldName,
            String tableName,
            ScanMode scanMode,
            MatchStrategy matchStrategy,
            AutocompleteScope scope
    ) {
        if (JDBC_INCLUDED) {
            return autocompleteJdbcMethod(fieldName, tableName, scanMode, matchStrategy, scope);
        }
        if (MONGO_INCLUDED) {
            return autocompleteMongoMethod(fieldName, scanMode, matchStrategy, scope);
        }
        var method = MethodSpec.methodBuilder(methodNameFor(fieldName))
                .addModifiers(Modifier.PUBLIC, Modifier.ABSTRACT)
                .addAnnotation(metadata(fieldName, scanMode, matchStrategy, scope))
                .addParameter(String.class, "query");
        scope.parameterNames().forEach(name -> method.addParameter(String.class, name));
        return method
                .addParameter(Pageable.class, "pageable")
                .returns(ParameterizedTypeName.get(List.class, String.class))
                .build();
    }

    private static String methodNameFor(String fieldName) {
        return "autocompleteBy" + toPascalCase(fieldName);
    }

    private static String unquoted(String quotedValue) {
        return quotedValue.replace("\"", "");
    }

    private static String quoted(String value) {
        return "\"" + value + "\"";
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
