package be.appify.prefab.core.service;

import be.appify.prefab.core.problem.BadRequestException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InputLimitsTest {
    private final InputLimits limits = new InputLimits(10);

    @Test
    void acceptsTextUpToTheMaximum() {
        assertThatCode(() -> limits.requireSearchText("search", "x".repeat(10))).doesNotThrowAnyException();
    }

    @Test
    void acceptsAnAbsentText() {
        assertThatCode(() -> limits.requireSearchText("search", null)).doesNotThrowAnyException();
    }

    @Test
    void rejectsLongerTextNamingTheParameterAndTheMaximum() {
        assertThatThrownBy(() -> limits.requireSearchText("search", "x".repeat(11)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("'search' is longer than the maximum of 10 characters");
    }

    @Test
    void rejectsAMaximumBelowOne() {
        assertThatThrownBy(() -> new InputLimits(0)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("prefab.input.max-search-length");
    }
}
