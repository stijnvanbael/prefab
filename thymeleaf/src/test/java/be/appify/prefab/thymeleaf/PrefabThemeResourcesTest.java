package be.appify.prefab.thymeleaf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import be.appify.prefab.core.logging.LogCapture;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

/** Serves the stylesheets over HTTP: the resource handler, not only the presence of the files, is under test. */
class PrefabThemeResourcesTest {
    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PrefabThymeleafAutoConfiguration.class))
            .withUserConfiguration(WebMvc.class);

    @Test
    void servesTheTokensAndComponentsOfTheDefaultTheme() {
        runner.run(context -> {
            var tokens = fetch(context, "/prefab/theme/tokens.css");
            var components = fetch(context, "/prefab/theme/components.css");

            assertThat(tokens.getResponse().getStatus()).isEqualTo(200);
            assertThat(tokens.getResponse().getContentType()).startsWith("text/css");
            assertThat(tokens.getResponse().getContentAsString()).contains("--prefab-color-bg");
            assertThat(components.getResponse().getStatus()).isEqualTo(200);
            assertThat(components.getResponse().getContentAsString()).contains("var(--prefab-color-fg)");
        });
    }

    @Test
    void servesTheStaticFilesOfTheSelectedTheme() {
        runner.withPropertyValues("prefab.thymeleaf.theme=test-theme").run(context -> {
            var extra = fetch(context, "/prefab/theme/extra.css");

            assertThat(extra.getResponse().getStatus()).isEqualTo(200);
            assertThat(extra.getResponse().getContentAsString()).contains("extra.css of the test theme");
        });
    }

    @Test
    void doesNotServeTheFilesOfAThemeThatIsNotSelected() {
        runner.run(context -> assertThat(fetch(context, "/prefab/theme/extra.css").getResponse().getStatus())
                .isEqualTo(404));
    }

    @Test
    void letsTheApplicationReplaceAFileOfTheTheme() {
        runner.withPropertyValues("prefab.thymeleaf.theme=test-theme").run(context -> assertThat(
                fetch(context, "/prefab/theme/precedence.css").getResponse().getContentAsString())
                .contains("of the application").doesNotContain("of the test theme"));
    }

    @Test
    void exposesNothingOutsideTheThreeLocations() {
        // Spring warns about each rejected traversal path, which is the point of this test.
        try (var log = LogCapture.of("org.springframework.web.servlet.resource.ResourceHandlerUtils")) {
            runner.withPropertyValues("prefab.thymeleaf.theme=test-theme").run(context -> {
                for (var path : new String[]{
                        "/prefab/theme/templates/prefab/screens/landing.html",
                        "/prefab/theme/theme.properties",
                        "/prefab/theme/..%2F..%2Ftemplates%2Fprefab%2Fscreens%2Flanding.html",
                        "/prefab/theme/%2e%2e/%2e%2e/application.properties",
                        "/prefab/theme/../theme.properties"}) {
                    assertThat(fetch(context, path).getResponse().getStatus()).as(path).isNotEqualTo(200);
                }
            });
        }
    }

    private static MvcResult fetch(WebApplicationContext context, String path) throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).build();
        return mvc.perform(get(path)).andReturn();
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    static class WebMvc {
    }
}
