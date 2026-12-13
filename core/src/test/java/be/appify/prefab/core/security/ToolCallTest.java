package be.appify.prefab.core.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ToolCallTest {

    @Test
    void treatsAMissingClientAndRequestIdAsEmpty() {
        var call = new ToolCall("t", "Order", "get", ToolKind.READ, ToolOutcome.OK, "user:alice", null, null);

        assertThat(call.clientId()).isEmpty();
        assertThat(call.requestId()).isEmpty();
    }

    @Test
    void requiresThePrincipal() {
        assertThatThrownBy(() -> new ToolCall("t", "Order", "get", ToolKind.READ, ToolOutcome.OK, null, "c", "1"))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void onlyReadingDoesNotMutate() {
        assertThat(ToolKind.READ.mutating()).isFalse();
        assertThat(ToolKind.CREATE.mutating()).isTrue();
        assertThat(ToolKind.UPDATE.mutating()).isTrue();
        assertThat(ToolKind.DELETE.mutating()).isTrue();
    }

    @Test
    void usesTheVocabularyOfTheSecurityModelForOutcomes() {
        assertThat(ToolOutcome.values()).extracting(ToolOutcome::key)
                .containsExactly("ok", "not-found", "denied", "invalid", "rate-limited", "error");
    }
}
