package be.appify.prefab.core.util;

import java.time.Duration;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * Bounds the cost of a type-ahead search with a text of the maximum length ({@code prefab.input.max-search-length},
 * 256 by default): the regular expression of MongoDB and of the in-memory search grows with the text, so the length
 * limit is what keeps one request from costing the database much more than a normal one.
 */
class TypeaheadQueryCostTest {
    private static final int MAX_SEARCH_LENGTH = 256;
    private static final int VALUE_LENGTH = 2_000;

    static Stream<Arguments> maximumLengthTexts() {
        return Stream.of(
                Arguments.of("one long word", "a".repeat(MAX_SEARCH_LENGTH)),
                Arguments.of("many one-letter words", "a ".repeat(MAX_SEARCH_LENGTH / 2)),
                Arguments.of("many short words", "ab ".repeat(MAX_SEARCH_LENGTH / 3)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("maximumLengthTexts")
    void theRegularExpressionGrowsLinearlyWithTheText(String name, String text) {
        assertThat(TypeaheadQuery.valueRegex(text).length()).isLessThanOrEqualTo(MAX_SEARCH_LENGTH * 20);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("maximumLengthTexts")
    void matchingAValueTakesBoundedTime(String name, String text) {
        var pattern = Pattern.compile(TypeaheadQuery.valueRegex(text), Pattern.CASE_INSENSITIVE);
        var values = Stream.of(
                "a".repeat(VALUE_LENGTH),
                "a ".repeat(VALUE_LENGTH / 2),
                "a-".repeat(VALUE_LENGTH / 2) + "!",
                "ab ".repeat(VALUE_LENGTH / 3) + "?").toList();

        assertTimeoutPreemptively(Duration.ofSeconds(5), () ->
                values.forEach(value -> pattern.matcher(value).find()));
    }
}
