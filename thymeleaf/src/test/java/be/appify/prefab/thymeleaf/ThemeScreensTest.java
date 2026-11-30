package be.appify.prefab.thymeleaf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import be.appify.prefab.thymeleaf.fixture.application.CategoryQuery;
import be.appify.prefab.thymeleaf.fixture.application.ProductQuery;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

/** The order of resolution: application, then the selected theme, then the defaults of Prefab. */
class ThemeScreensTest {
    private static final PrefabThymeleafProperties PROPERTIES = new PrefabThymeleafProperties("Application", "/ui",
            "test-theme", List.of("/css/brand.css"), true, new PrefabThymeleafProperties.Navigation(List.of(), Map.of()));

    private final ScreenFixture fixture = new ScreenFixture(PROPERTIES,
            PrefabThemes.select(new PathMatchingResourcePatternResolver(), "test-theme"));

    @Test
    void aScreenOfTheThemeReplacesTheDefault() throws Exception {
        when(fixture.products.getList(any(ProductQuery.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        assertThat(html("/ui/products")).contains("Themed list").doesNotContain("There is nothing to show yet");
    }

    @Test
    void theApplicationsOwnScreenWinsOverTheThemes() throws Exception {
        when(fixture.categories.getList(any(CategoryQuery.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        assertThat(html("/ui/categories")).contains("Our categories").doesNotContain("Themed list");
    }

    @Test
    void aSharedPageOfTheThemeReplacesTheSharedPageOfPrefab() throws Exception {
        assertThat(html("/ui")).contains("Themed landing");
    }

    @Test
    void linksTheStylesheetsOfTheThemeInsteadOfInliningStyles() throws Exception {
        var html = html("/ui");

        assertThat(html).contains("<link rel=\"stylesheet\" href=\"/prefab/theme/tokens.css\">",
                        "<link rel=\"stylesheet\" href=\"/prefab/theme/components.css\">",
                        "<link rel=\"stylesheet\" href=\"/prefab/theme/extra.css\">",
                        "<link rel=\"stylesheet\" href=\"/css/brand.css\">")
                .doesNotContain("<style");
    }

    @Test
    void linksTheApplicationsOwnStylesheetsLast() throws Exception {
        var html = html("/ui");

        assertThat(html.indexOf("/css/brand.css")).isGreaterThan(html.indexOf("/prefab/theme/extra.css"));
    }

    private String html(String url) throws Exception {
        return fixture.mvc.perform(get(url)).andReturn().getResponse().getContentAsString().replaceAll("\\s+", " ");
    }
}
