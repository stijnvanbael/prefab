package be.appify.prefab.thymeleaf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class ReferenceChoicesTest {

    @Test
    void offersTheChoicesOfTheProviderOfTheReferencedAggregate() {
        var choices = new ReferenceChoices(() -> List.of(provider("a.Category", () -> List.of(new FormOption("1", "One")))));

        assertThat(choices.of("a.Category")).contains(List.of(new FormOption("1", "One")));
        assertThat(choices.of("a.Other")).isEmpty();
    }

    @Test
    void offersNothingWhenTheUserMayNotListTheAggregate() {
        var choices = new ReferenceChoices(() -> List.of(provider("a.Category", () -> {
            throw new AccessDeniedException("denied");
        })));

        assertThat(choices.of("a.Category")).isEmpty();
    }

    @Test
    void doesNotHideOtherFailures() {
        var choices = new ReferenceChoices(() -> List.of(provider("a.Category", () -> {
            throw new IllegalStateException("broken");
        })));

        assertThatThrownBy(() -> choices.of("a.Category")).isInstanceOf(IllegalStateException.class);
    }

    private static ReferenceChoiceProvider provider(String type, java.util.function.Supplier<List<FormOption>> choices) {
        return new ReferenceChoiceProvider() {
            @Override
            public String targetType() {
                return type;
            }

            @Override
            public List<FormOption> choices(int limit) {
                return choices.get();
            }
        };
    }
}
