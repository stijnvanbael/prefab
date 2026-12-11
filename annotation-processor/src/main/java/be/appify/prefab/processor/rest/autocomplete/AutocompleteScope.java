package be.appify.prefab.processor.rest.autocomplete;

import be.appify.prefab.core.annotations.Owner;
import be.appify.prefab.core.annotations.TenantId;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.VariableManifest;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static be.appify.prefab.processor.CaseUtil.toSnakeCase;

/**
 * The tenant and owner properties an autocomplete query is restricted to. Autocomplete returns distinct values of a
 * column, so it cannot be scoped after the fact: the restriction has to be part of the query, or the suggestions would
 * reveal the values of other tenants and owners.
 *
 * <p>Each scope property becomes one {@code String} parameter that follows the query. A {@code null} argument leaves
 * the property unrestricted, which is how the tenant filter is disabled and how a bypassing principal reaches every
 * owner.</p>
 *
 * @param properties the scope property names: the tenant first, then the owner
 */
record AutocompleteScope(List<String> properties) {

    static AutocompleteScope of(ClassManifest manifest) {
        var properties = new ArrayList<String>();
        manifest.fields().stream()
                .filter(field -> field.hasAnnotation(TenantId.class))
                .map(VariableManifest::name)
                .findFirst()
                .ifPresent(properties::add);
        manifest.fields().stream()
                .filter(field -> field.hasAnnotation(Owner.class))
                .map(VariableManifest::name)
                .findFirst()
                .ifPresent(properties::add);
        return new AutocompleteScope(List.copyOf(properties));
    }

    boolean isEmpty() {
        return properties.isEmpty();
    }

    List<String> parameterNames() {
        return IntStream.range(0, properties.size()).mapToObj(index -> "scope" + index).toList();
    }

    /** SQL conditions that restrict the query; the cast tells PostgreSQL the type of an untyped null parameter. */
    String jdbcConditions() {
        var conditions = new StringBuilder();
        for (var index = 0; index < properties.size(); index++) {
            var column = "\"" + toSnakeCase(properties.get(index)) + "\"";
            conditions.append(" AND (CAST(:scope").append(index).append(" AS VARCHAR) IS NULL OR ")
                    .append(column).append(" = :scope").append(index).append(")");
        }
        return conditions.toString();
    }

    /** Aggregation stages that restrict the query; {@code $literal} keeps a value from being read as a field path. */
    List<String> mongoStages() {
        return IntStream.range(0, properties.size())
                .mapToObj(index -> "{ '$match': { '$expr': { '$or': [ "
                        + "{ '$eq': [ { '$literal': ?" + (index + 1) + " }, null ] }, "
                        + "{ '$eq': [ '$" + properties.get(index) + "', { '$literal': ?" + (index + 1) + " } ] } ] } } }")
                .toList();
    }
}
