package be.appify.prefab.processor.error;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class NameSuggestionsTest {
    private static final List<String> NAMES = List.of("customerId", "createdAt", "status");

    @ParameterizedTest
    @CsvSource({
            "custmerId,customerId",
            "CustomerId,customerId",
            "customer,customerId",
            "stauts,status",
            "creatdAt,createdAt"
    })
    void suggestsTheClosestName(String unknown, String expected) {
        assertThat(NameSuggestions.closest(unknown, NAMES)).contains(expected);
    }

    @Test
    void prefersTheNearestOfSeveralCandidates() {
        assertThat(NameSuggestions.closest("statuss", List.of("status", "statusCode", "state"))).contains("status");
    }

    @Test
    void suggestsNothingWhenNoCandidateIsClose() {
        assertThat(NameSuggestions.closest("quantity", NAMES)).isEmpty();
    }

    @Test
    void neverSuggestsTheNameItself() {
        assertThat(NameSuggestions.closest("status", NAMES)).isEmpty();
    }

    @Test
    void breaksTiesDeterministically() {
        assertThat(NameSuggestions.closest("ab", List.of("ac", "aa"))).contains("aa");
    }

    @Test
    void hintsAtTheClosestName() {
        assertThat(NameSuggestions.hint("custmerId", NAMES)).isEqualTo("Did you mean 'customerId'?");
    }

    @Test
    void listsTheValidNamesWhenThereAreFewAndNoneIsClose() {
        assertThat(NameSuggestions.hint("quantity", NAMES))
                .isEqualTo("Valid names: 'customerId', 'createdAt', 'status'.");
    }

    @Test
    void staysSilentWhenThereAreManyNamesAndNoneIsClose() {
        var many = IntStream.rangeClosed(1, NameSuggestions.MAX_LISTED + 1).mapToObj(i -> "field" + i).toList();

        assertThat(NameSuggestions.hint("quantity", many)).isEmpty();
    }

    @Test
    void staysSilentWithoutCandidates() {
        assertThat(NameSuggestions.hint("quantity", List.of())).isEmpty();
    }

    @Test
    void appendsTheHintToTheMessageOnTheSameLine() {
        assertThat(NameSuggestions.withHint("unknown property 'custmerId'", "custmerId", NAMES))
                .isEqualTo("unknown property 'custmerId' Did you mean 'customerId'?");
    }

    @Test
    void leavesTheMessageAloneWithoutAHint() {
        assertThat(NameSuggestions.withHint("unknown property 'x'", "x", List.of())).isEqualTo("unknown property 'x'");
    }
}
