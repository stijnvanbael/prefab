package be.appify.prefab.thymeleaf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import be.appify.prefab.core.service.Reference;
import be.appify.prefab.thymeleaf.fixture.ProductVariant;
import be.appify.prefab.thymeleaf.fixture.application.CategoryQuery;
import be.appify.prefab.thymeleaf.fixture.application.ProductVariantQuery;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.web.servlet.MvcResult;

class ShellScreenTest {
    private final ScreenFixture fixture = new ScreenFixture();

    @Test
    void everyScreenShowsTheApplicationTitleAndTheNavigationToEveryTopLevelAggregateAndView() throws Exception {
        var html = content(perform("/ui/categories"));

        assertThat(html).contains("<header class=\"prefab-header\"", "class=\"prefab-brand\" href=\"/ui\">Application</a>")
                .contains("<nav class=\"prefab-nav\" aria-label=\"Main\">")
                .contains(">Products</a>", ">Categories</a>", ">Product summaries</a>", ">Articles</a>");
    }

    @Test
    void aChildAggregateGetsNoLinkOfItsOwnBecauseItsListNeedsAParent() throws Exception {
        assertThat(content(perform("/ui/categories"))).doesNotContain("href=\"/ui/product-variants\"")
                .doesNotContain("<a href=\"/ui/products/{}");
    }

    @Test
    void marksTheLinkOfTheCurrentSectionForAssistiveTechnology() throws Exception {
        when(fixture.products.getById("p-1")).thenReturn(Optional.empty());

        var html = content(perform("/ui/categories"));

        assertThat(html).contains("<a href=\"/ui/categories\" aria-current=\"page\">Categories</a>")
                .contains("<a href=\"/ui/products\">Products</a>");
    }

    @Test
    void anApplicationPageUsesTheSameLayoutAndAppearsInTheNavigation() throws Exception {
        var html = content(perform("/ui/reports"));

        assertThat(html).contains("<h1>Sales reports</h1>", "<title>Sales reports</title>")
                .contains("class=\"prefab-skip-link\"", "class=\"prefab-header\"")
                .contains("<span class=\"prefab-nav-heading\"", ">Insight</span>")
                .contains("<a href=\"/ui/reports\" aria-current=\"page\">Reports</a>")
                .contains(">Products</a>");
    }

    @Test
    void breadcrumbsOfAChildFollowItsParentPath() throws Exception {
        when(fixture.variants.belongsToParent("p-1", "v-1")).thenReturn(true);
        when(fixture.variants.getById("v-1")).thenReturn(Optional.of(variant()));
        when(fixture.variants.getList(any(ProductVariantQuery.class)))
                .thenReturn(new PageImpl<>(List.of(variant()), PageRequest.of(0, 20), 1));

        var html = content(perform("/ui/products/p-1/product-variants/v-1"));

        assertThat(html).contains("<nav class=\"prefab-breadcrumbs\" aria-label=\"Breadcrumb\">")
                .containsSubsequence("<a href=\"/ui\">Home</a>", "<a href=\"/ui/products\">Products</a>",
                        "<a href=\"/ui/products/p-1\">Product</a>",
                        "<a href=\"/ui/products/p-1/product-variants\">Product variants</a>",
                        "<span aria-current=\"page\">Product variant</span>");
    }

    @Test
    void breadcrumbsAlsoCoverFormsAndErrorScreens() throws Exception {
        when(fixture.categories.getList(any(CategoryQuery.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));
        assertThat(content(perform("/ui/products/new"))).containsSubsequence("<a href=\"/ui\">Home</a>",
                "<a href=\"/ui/products\">Products</a>", "<span aria-current=\"page\">New product</span>");
        when(fixture.products.getById("missing")).thenReturn(Optional.empty());
        assertThat(content(perform("/ui/products/missing"))).containsSubsequence("<a href=\"/ui\">Home</a>",
                "<a href=\"/ui/products\">Products</a>", "<span aria-current=\"page\">Not found</span>");
    }

    @Test
    void theLandingPageHasNoBreadcrumbsButLinksToEverythingTheUserMayOpen() throws Exception {
        var html = content(perform("/ui"));

        assertThat(html).contains("<h1>Application</h1>", "class=\"prefab-landing-group\"")
                .contains("<a href=\"/ui/products\">Products</a>", "<a href=\"/ui/reports\">Reports</a>")
                .doesNotContain("aria-label=\"Breadcrumb\"");
    }

    @Test
    void showsTheSignedInUser() throws Exception {
        var html = content(fixture.mvc.perform(get("/ui").principal(() -> "ada")).andReturn());

        assertThat(html).contains("Signed in as <strong>ada</strong>");
        assertThat(content(perform("/ui"))).doesNotContain("Signed in as");
    }

    @Test
    void usesTheConfiguredTitleHomePathGroupsAndOrder() throws Exception {
        var configured = new ScreenFixture(new PrefabThymeleafProperties("Shop floor", "/ui", "default", List.of(), true,
                new PrefabThymeleafProperties.Navigation(List.of("Catalog"), Map.of(
                        "products", new PrefabThymeleafProperties.Item("Catalog", 1, null, false),
                        "categories", new PrefabThymeleafProperties.Item("Catalog", 2, null, false),
                        "articles", new PrefabThymeleafProperties.Item(null, null, null, true)))));

        var html = content(configured.mvc.perform(get("/ui")).andReturn());

        assertThat(html).contains("class=\"prefab-brand\" href=\"/ui\">Shop floor</a>")
                .containsSubsequence(">Catalog</span>", ">Products</a>", ">Categories</a>")
                .doesNotContain(">Articles</a>");
    }

    @Test
    void skipsTheMainContentWithTheKeyboard() throws Exception {
        assertThat(content(perform("/ui/categories"))).containsSubsequence("href=\"#main\"", "<header", "<main id=\"main\"");
    }

    private static ProductVariant variant() {
        return new ProductVariant(Reference.fromId("v-1"), 0, Reference.fromId("p-1"), "SKU-1", "Label SKU-1");
    }

    private MvcResult perform(String url) throws Exception {
        return fixture.mvc.perform(get(url)).andReturn();
    }

    private static String content(MvcResult result) throws IOException {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
