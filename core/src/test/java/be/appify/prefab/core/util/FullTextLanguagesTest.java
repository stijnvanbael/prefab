package be.appify.prefab.core.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FullTextLanguagesTest {
    @Test
    void listsEveryKnownLanguageInAlphabeticalOrder() {
        var names = FullTextLanguages.names();

        assertThat(names).isSorted().contains("english", FullTextLanguages.NEUTRAL)
                .allSatisfy(name -> assertThat(FullTextLanguages.isKnown(name)).isTrue());
    }
}
