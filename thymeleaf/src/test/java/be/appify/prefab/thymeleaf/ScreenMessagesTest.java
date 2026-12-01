package be.appify.prefab.thymeleaf;

import be.appify.prefab.thymeleaf.fixture.Article;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ScreenMessagesTest {
    @Test
    void reportsMissingLabelEnumAndHelpTranslationsFromManifest() {
        var manifest = ScreenTemplateManifest.of("example.Article", Set.of("list"),
                Map.of("title", String.class.getCanonicalName(),
                        "status", Article.Status.class.getCanonicalName(),
                        "available", Boolean.class.getCanonicalName()),
                Article.class)
                .withMessageKeys(Set.of("prefab.example.Article.title.help"));
        var messages = new StaticMessageSource();
        messages.addMessage("prefab.example.Article.title.label", Locale.FRENCH, "Titre");

        assertThat(ScreenMessages.missingTranslations(manifest, messages, Locale.FRENCH))
                .contains("prefab.example.Article.title",
                        "prefab.example.Article.status.label",
                        "prefab.example.Article.title.help",
                        "prefab.boolean.true",
                        "prefab.boolean.false",
                        "prefab.enum.%s.DRAFT.label".formatted(Article.Status.class.getCanonicalName()))
                .contains("prefab.enum.%s.PUBLISHED.label".formatted(Article.Status.class.getCanonicalName()));
    }

    @Test
    void reportsOnlyKeysMissingFromTheRequestedLocale() {
        var messages = new StaticMessageSource();
        messages.addMessage("prefab.example.name.label", Locale.FRENCH, "Nom");

        assertThat(ScreenMessages.missingTranslations(
                Set.of("prefab.example.name.label", "prefab.example.name.help"),
                messages,
                Locale.FRENCH))
                .containsExactly("prefab.example.name.help");
    }
}
