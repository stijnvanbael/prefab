package be.appify.prefab.processor.rest.autocomplete;

import be.appify.prefab.core.annotations.operation.MatchStrategy;
import be.appify.prefab.core.annotations.operation.ScanMode;
import be.appify.prefab.core.util.InitialsExpression;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("AutocompleteRepositoryWriter")
class AutocompleteRepositoryWriterTest {

    // -------------------------------------------------------------------------
    // JDBC — ScanMode
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("JDBC PREFIX EXACT generates LIKE CONCAT(:query, '%')")
    void jdbcPrefixExact() {
        var source = AutocompleteRepositoryWriter
                .autocompleteJdbcMethod("brand", "product", ScanMode.PREFIX, MatchStrategy.EXACT)
                .toString();

        assertTrue(source.contains("\\\"brand\\\" LIKE CONCAT(:query, '%')"));
        assertFalse(source.contains("LOWER"));
        assertTrue(source.contains("autocompleteByBrand("));
    }

    @Test
    @DisplayName("JDBC PREFIX IGNORE_CASE generates LOWER(col) LIKE LOWER(CONCAT(:query, '%'))")
    void jdbcPrefixIgnoreCase() {
        var source = AutocompleteRepositoryWriter
                .autocompleteJdbcMethod("brand", "product", ScanMode.PREFIX, MatchStrategy.IGNORE_CASE)
                .toString();

        assertTrue(source.contains("LOWER(\\\"brand\\\") LIKE LOWER(CONCAT(:query, '%'))"));
    }

    @Test
    @DisplayName("JDBC PREFIX FUZZY uses <% operator — only matches prefix-positioned similar words")
    void jdbcPrefixFuzzy() {
        var source = AutocompleteRepositoryWriter
                .autocompleteJdbcMethod("brand", "product", ScanMode.PREFIX, MatchStrategy.FUZZY)
                .toString();

        assertTrue(source.contains("LOWER(:query) <% LOWER(\\\"brand\\\")"));
        assertFalse(source.contains("LIKE"));
        assertFalse(source.replace("word_similarity", "").contains("similarity("));
    }

    @Test
    @DisplayName("JDBC CONTAINS EXACT generates LIKE CONCAT('%', :query, '%')")
    void jdbcContainsExact() {
        var source = AutocompleteRepositoryWriter
                .autocompleteJdbcMethod("brand", "product", ScanMode.CONTAINS, MatchStrategy.EXACT)
                .toString();

        assertTrue(source.contains("\\\"brand\\\" LIKE CONCAT('%', :query, '%')"));
        assertFalse(source.contains("LOWER"));
    }

    @Test
    @DisplayName("JDBC CONTAINS IGNORE_CASE generates LOWER(col) LIKE LOWER(CONCAT('%', :query, '%'))")
    void jdbcContainsIgnoreCase() {
        var source = AutocompleteRepositoryWriter
                .autocompleteJdbcMethod("name", "product", ScanMode.CONTAINS, MatchStrategy.IGNORE_CASE)
                .toString();

        assertTrue(source.contains("LOWER(\\\"name\\\") LIKE LOWER(CONCAT('%', :query, '%'))"));
        assertTrue(source.contains("SELECT DISTINCT \\\"name\\\" FROM \\\"product\\\""));
        assertTrue(source.contains("ORDER BY \\\"name\\\""));
        assertTrue(source.contains("autocompleteByName("));
    }

    @Test
    @DisplayName("JDBC CONTAINS FUZZY uses full-string similarity for whole-value fuzzy matching")
    void jdbcContainsFuzzy() {
        var source = AutocompleteRepositoryWriter
                .autocompleteJdbcMethod("brand", "product", ScanMode.CONTAINS, MatchStrategy.FUZZY)
                .toString();

        assertTrue(source.contains("similarity(LOWER(\\\"brand\\\"), LOWER(:query)) > 0.3"));
        assertFalse(source.contains("word_similarity"));
        assertFalse(source.contains("LIKE"));
    }

    // -------------------------------------------------------------------------
    // MongoDB — ScanMode
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("Mongo PREFIX EXACT generates anchored regex without options")
    void mongoPrefixExact() {
        var source = AutocompleteRepositoryWriter
                .autocompleteMongoMethod("name", ScanMode.PREFIX, MatchStrategy.EXACT)
                .toString();

        assertTrue(source.contains("'$regex': '^?0'"));
        assertFalse(source.contains("$options"));
        assertTrue(source.contains("autocompleteByName("));
    }

    @Test
    @DisplayName("Mongo PREFIX IGNORE_CASE generates anchored regex with 'i' option")
    void mongoPrefixIgnoreCase() {
        var source = AutocompleteRepositoryWriter
                .autocompleteMongoMethod("name", ScanMode.PREFIX, MatchStrategy.IGNORE_CASE)
                .toString();

        assertTrue(source.contains("'$regex': '^?0'"));
        assertTrue(source.contains("'$options': 'i'"));
    }

    @Test
    @DisplayName("Mongo PREFIX FUZZY falls back to anchored case-insensitive regex")
    void mongoPrefixFuzzy() {
        var source = AutocompleteRepositoryWriter
                .autocompleteMongoMethod("name", ScanMode.PREFIX, MatchStrategy.FUZZY)
                .toString();

        assertTrue(source.contains("'$regex': '^?0'"));
        assertTrue(source.contains("'$options': 'i'"));
    }

    @Test
    @DisplayName("Mongo CONTAINS EXACT generates unanchored regex without options")
    void mongoContainsExact() {
        var source = AutocompleteRepositoryWriter
                .autocompleteMongoMethod("name", ScanMode.CONTAINS, MatchStrategy.EXACT)
                .toString();

        assertTrue(source.contains("'$regex': '?0'"));
        assertFalse(source.contains("$options"));
        assertFalse(source.contains("^?0"));
    }

    @Test
    @DisplayName("Mongo CONTAINS IGNORE_CASE generates unanchored regex with 'i' option")
    void mongoContainsIgnoreCase() {
        var source = AutocompleteRepositoryWriter
                .autocompleteMongoMethod("name", ScanMode.CONTAINS, MatchStrategy.IGNORE_CASE)
                .toString();

        assertTrue(source.contains("'$regex': '?0'"));
        assertTrue(source.contains("'$options': 'i'"));
        assertTrue(source.contains("'$group': { '_id': '$name' }"));
        assertTrue(source.contains("'$sort': { '_id': 1 }"));
    }

    @Test
    @DisplayName("Mongo CONTAINS FUZZY falls back to unanchored case-insensitive regex")
    void mongoContainsFuzzy() {
        var source = AutocompleteRepositoryWriter
                .autocompleteMongoMethod("name", ScanMode.CONTAINS, MatchStrategy.FUZZY)
                .toString();

        assertTrue(source.contains("'$regex': '?0'"));
        assertTrue(source.contains("'$options': 'i'"));
    }

    @Test
    @DisplayName("JDBC FULL_TEXT matches every word as prefix and the initials, on the indexed expressions")
    void jdbcFullText() {
        var source = AutocompleteRepositoryWriter
                .autocompleteJdbcMethod("brand", "product", ScanMode.PREFIX, MatchStrategy.FULL_TEXT)
                .toString();

        assertTrue(source.contains("to_tsvector('simple', coalesce(\\\"brand\\\", ''))"));
        assertTrue(source.contains("to_tsquery('simple', regexp_replace("));
        assertTrue(source.contains("':* & '"));
        assertTrue(source.contains("regexp_replace(:query, '[^[:alnum:]]+', ' ', 'g')"));
        assertTrue(source.contains(InitialsExpression.of("brand").replace("\\", "\\\\").replace("\"", "\\\"") + " LIKE lower("));
        assertFalse(source.contains("word_similarity"));
    }

    @Test
    @DisplayName("JDBC FULL_TEXT_FUZZY also accepts words that are similar or a prefix")
    void jdbcFullTextFuzzy() {
        var source = AutocompleteRepositoryWriter
                .autocompleteJdbcMethod("brand", "product", ScanMode.PREFIX, MatchStrategy.FULL_TEXT_FUZZY)
                .toString();

        assertTrue(source.contains("NOT EXISTS (SELECT 1 FROM regexp_split_to_table("));
        assertTrue(source.contains("word_similarity(word, \\\"brand\\\") >= 0.3"));
        assertTrue(source.contains("to_tsquery('simple', word || ':*')"));
    }

    @Test
    @DisplayName("Mongo FULL_TEXT matches the complete regular expression built by the service, ignoring case")
    void mongoFullText() {
        var source = AutocompleteRepositoryWriter
                .autocompleteMongoMethod("name", ScanMode.PREFIX, MatchStrategy.FULL_TEXT)
                .toString();

        assertTrue(source.contains("'$regex': '?0'"));
        assertTrue(source.contains("'$options': 'i'"));
        assertFalse(source.contains("^?0"));
    }

    // -------------------------------------------------------------------------
    // Common structure assertions
    // -------------------------------------------------------------------------

    @ParameterizedTest
    @EnumSource(MatchStrategy.class)
    @DisplayName("JDBC method always includes explicit limit/offset parameters and ORDER BY")
    void jdbcAlwaysHasLimitOffsetAndOrderBy(MatchStrategy strategy) {
        var source = AutocompleteRepositoryWriter
                .autocompleteJdbcMethod("field", "table", ScanMode.PREFIX, strategy)
                .toString();

        assertTrue(source.contains("limit"));
        assertTrue(source.contains("offset"));
        assertFalse(source.contains("Pageable pageable"));
        assertTrue(source.contains("LIMIT :limit OFFSET :offset"));
        assertTrue(source.contains("ORDER BY"));
    }

    @ParameterizedTest
    @EnumSource(MatchStrategy.class)
    @DisplayName("Mongo method always includes group and sort aggregation stages")
    void mongoAlwaysHasGroupAndSort(MatchStrategy strategy) {
        var source = AutocompleteRepositoryWriter
                .autocompleteMongoMethod("field", ScanMode.CONTAINS, strategy)
                .toString();

        assertTrue(source.contains("'$group'"));
        assertTrue(source.contains("'$sort'"));
    }

    @ParameterizedTest
    @EnumSource(MatchStrategy.class)
    @DisplayName("JDBC method carries runtime metadata with the declared scan mode and match strategy")
    void jdbcCarriesRuntimeMetadata(MatchStrategy strategy) {
        var source = AutocompleteRepositoryWriter
                .autocompleteJdbcMethod("brand", "product", ScanMode.CONTAINS, strategy)
                .toString();

        assertMetadata(source, ScanMode.CONTAINS, strategy);
    }

    @ParameterizedTest
    @EnumSource(MatchStrategy.class)
    @DisplayName("Mongo method carries runtime metadata with the declared scan mode and match strategy")
    void mongoCarriesRuntimeMetadata(MatchStrategy strategy) {
        var source = AutocompleteRepositoryWriter
                .autocompleteMongoMethod("brand", ScanMode.PREFIX, strategy)
                .toString();

        assertMetadata(source, ScanMode.PREFIX, strategy);
    }

    private static void assertMetadata(String source, ScanMode scanMode, MatchStrategy strategy) {
        assertTrue(source.contains("@be.appify.prefab.core.annotations.operation.AutocompleteQuery("));
        assertTrue(source.contains("property = \"brand\""));
        assertTrue(source.contains("scanMode = be.appify.prefab.core.annotations.operation.ScanMode." + scanMode.name()));
        assertTrue(source.contains(
                "matchStrategy = be.appify.prefab.core.annotations.operation.MatchStrategy." + strategy.name()));
    }
}
