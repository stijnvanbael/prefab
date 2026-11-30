package be.appify.prefab.example.theme;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import be.appify.prefab.thymeleaf.PrefabThemes;
import be.appify.prefab.thymeleaf.PrefabThymeleafAutoConfiguration;
import be.appify.prefab.thymeleaf.ThemeAccessibility;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

/** Verifies the packaged theme the way an application meets it: selected by id, served over HTTP, accessible. */
class HighContrastThemeTest {
    private static final String THEME = "META-INF/prefab/themes/high-contrast/";

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    PrefabThymeleafAutoConfiguration.class))
            .withUserConfiguration(WebMvc.class)
            .withPropertyValues("prefab.thymeleaf.theme=high-contrast");

    @Test
    void isFoundByItsIdAndLinksItsOwnStylesheet() {
        var theme = PrefabThemes.select(new PathMatchingResourcePatternResolver(), "high-contrast");

        assertThat(theme.name()).isEqualTo("High contrast");
        assertThat(theme.stylesheets()).containsExactly(
                "/prefab/theme/tokens.css", "/prefab/theme/components.css", "/prefab/theme/high-contrast.css");
    }

    @Test
    void replacesTheTokensAndKeepsPrefabsComponents() {
        runner.run(context -> {
            var mvc = MockMvcBuilders.webAppContextSetup(context).build();

            var tokens = mvc.perform(get("/prefab/theme/tokens.css")).andReturn().getResponse();
            var components = mvc.perform(get("/prefab/theme/components.css")).andReturn().getResponse();

            assertThat(tokens.getContentAsString()).contains("tokens of the high-contrast theme");
            assertThat(components.getContentAsString()).contains("Component styles of the Prefab Thymeleaf frontend");
        });
    }

    @Test
    void servesItsStylesheetAndImage() {
        runner.run(context -> {
            var mvc = MockMvcBuilders.webAppContextSetup(context).build();

            var stylesheet = mvc.perform(get("/prefab/theme/high-contrast.css")).andReturn().getResponse();
            var image = mvc.perform(get("/prefab/theme/images/mark.svg")).andReturn().getResponse();

            assertThat(stylesheet.getStatus()).isEqualTo(200);
            assertThat(image.getStatus()).isEqualTo(200);
            assertThat(image.getContentType()).startsWith("image/svg+xml");
        });
    }

    @Test
    void overridesTheFlashTemplate() throws IOException {
        var template = read(THEME + "templates/prefab/fragments/flash.html");

        assertThat(template).contains("Notice:");
    }

    @Test
    void keepsATextContrastOfSevenToOneAndAnAccessibleFocusRing() throws IOException {
        var tokens = read(THEME + "static/tokens.css");
        var components = read("META-INF/prefab/thymeleaf/static/components.css");
        var additions = read(THEME + "static/high-contrast.css");

        assertThat(ThemeAccessibility.contrastViolations(7.0 / ThemeAccessibility.TEXT, tokens)).isEmpty();
        assertThat(ThemeAccessibility.focusViolations(components)).isEmpty();
        assertThat(ThemeAccessibility.hardCodedColors(additions)).isEmpty();
        assertThat(ThemeAccessibility.hardCodedColors(components)).isEmpty();
    }

    private static String read(String path) throws IOException {
        try (var in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    static class WebMvc {
    }
}
