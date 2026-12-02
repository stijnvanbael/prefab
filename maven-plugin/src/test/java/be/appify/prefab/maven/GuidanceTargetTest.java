package be.appify.prefab.maven;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GuidanceTargetTest {
    @Test
    void blankMeansTheDefaultTargets() {
        assertThat(GuidanceTarget.parse(null)).isEqualTo(GuidanceTarget.DEFAULTS);
        assertThat(GuidanceTarget.parse("  ")).containsExactlyInAnyOrder(GuidanceTarget.CLAUDE, GuidanceTarget.AGENTS);
    }

    @Test
    void parsesCommaSeparatedNamesIgnoringCaseAndSpaces() {
        assertThat(GuidanceTarget.parse("Copilot, cursor")).containsExactlyInAnyOrder(
                GuidanceTarget.COPILOT, GuidanceTarget.CURSOR);
    }

    @Test
    void rejectsUnknownTargetsAndListsTheValidOnes() {
        assertThatThrownBy(() -> GuidanceTarget.parse("claude,vim"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("'vim'")
                .hasMessageContaining("claude, agents, copilot, cursor");
    }
}
