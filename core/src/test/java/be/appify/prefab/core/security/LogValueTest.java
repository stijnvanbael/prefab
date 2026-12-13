package be.appify.prefab.core.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LogValueTest {

    @Test
    void replacesControlAndLineSeparatorCharacters() {
        assertThat(LogValue.clean("a\nb\rc\u0000d e")).isEqualTo("a?b?c?d?e");
    }

    @Test
    void cutsAtSixtyFourCharacters() {
        assertThat(LogValue.clean("x".repeat(100))).hasSize(64);
    }

    @Test
    void turnsNullIntoAnEmptyValue() {
        assertThat(LogValue.clean(null)).isEmpty();
    }

    @Test
    void keepsOrdinaryValues() {
        assertThat(LogValue.clean("client-1.web")).isEqualTo("client-1.web");
    }
}
