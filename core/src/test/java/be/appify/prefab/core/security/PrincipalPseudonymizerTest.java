package be.appify.prefab.core.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PrincipalPseudonymizerTest {

    @Test
    void givesTheSamePrincipalTheSamePseudonym() {
        var pseudonymizer = PrincipalPseudonymizer.withKey("key");

        assertThat(pseudonymizer.of("user:alice")).isEqualTo(pseudonymizer.of("user:alice"));
    }

    @Test
    void givesDifferentPrincipalsDifferentPseudonyms() {
        var pseudonymizer = PrincipalPseudonymizer.withKey("key");

        assertThat(pseudonymizer.of("user:alice")).isNotEqualTo(pseudonymizer.of("user:bob"));
    }

    @Test
    void dependsOnTheKeySoAGuessedNameCannotBeChecked() {
        assertThat(PrincipalPseudonymizer.withKey("one").of("user:alice"))
                .isNotEqualTo(PrincipalPseudonymizer.withKey("two").of("user:alice"));
    }

    @Test
    void isTwelveHexadecimalCharactersThatDoNotContainThePrincipal() {
        var pseudonym = PrincipalPseudonymizer.random().of("user:alice");

        assertThat(pseudonym).matches("[0-9a-f]{12}");
    }

    @Test
    void differsBetweenRandomKeys() {
        assertThat(PrincipalPseudonymizer.random().of("user:alice"))
                .isNotEqualTo(PrincipalPseudonymizer.random().of("user:alice"));
    }
}
