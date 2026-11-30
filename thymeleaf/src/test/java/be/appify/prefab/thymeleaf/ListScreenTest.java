package be.appify.prefab.thymeleaf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import be.appify.prefab.core.service.Reference;
import be.appify.prefab.thymeleaf.fixture.Article;
import be.appify.prefab.thymeleaf.fixture.Category;
import be.appify.prefab.thymeleaf.fixture.Product;
import be.appify.prefab.thymeleaf.fixture.application.ArticleQuery;
import be.appify.prefab.thymeleaf.fixture.application.ProductQuery;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.web.servlet.MvcResult;

class ListScreenTest {
    private static final Reference<Category> CATEGORY = Reference.fromId("cat 1");

    private ScreenFixture fixture;

    @BeforeEach
    void setUp() {
        fixture = new ScreenFixture();
    }

    @Test
    void rendersEveryProductAsRowWithLinkToItsDetailScreenAndItsCategory() throws Exception {
        returnProducts(2, 0, 20, product("p-1", "Anvil"), product("p-2", "Bolt"));

        var html = html("/ui/products");

        assertThat(html).contains("<h1>Products</h1>")
                .contains("<a href=\"/ui/products/p-1\">", "Anvil")
                .contains("<a href=\"/ui/products/p-2\">", "Bolt")
                .contains("<a href=\"/ui/categories/cat%201\">cat 1</a>")
                .contains("2</span> in total");
    }

    @Test
    void neverShowsOmittedIdVersionOrBinaryColumnsInTheTable() throws Exception {
        returnProducts(1, 0, 20, product("p-1", "Anvil"));

        var html = html("/ui/products");

        assertThat(html).contains(">Name<", ">Brand<", ">Category<", ">Price<")
                .doesNotContain(">Internal note<", ">Version<", ">Image<", "secret");
    }

    @Test
    void offersAnInputForEveryFilterAndKeepsTheirValuesFromTheUrl() throws Exception {
        returnProducts(0, 0, 20);

        var html = html("/ui/products?query=hammer&brand=Acme&priceGreaterThanOrEqual=10&priceLessThanOrEqual=99.5");

        assertThat(html)
                .contains("name=\"query\"", "type=\"search\"", "value=\"hammer\"")
                .contains("name=\"brand\"", "value=\"Acme\"")
                .contains("name=\"category\"")
                .contains("name=\"priceGreaterThanOrEqual\"", "value=\"10\"", "at least")
                .contains("name=\"priceLessThanOrEqual\"", "value=\"99.5\"", "at most");
    }

    @Test
    void bindsFilterPagingAndSortStateFromTheUrlToTheGeneratedQuery() throws Exception {
        returnProducts(0, 2, 5);

        html("/ui/products?brand=Acme&priceGreaterThanOrEqual=10&sort=price,desc&page=2&size=5");

        var query = ArgumentCaptor.forClass(ProductQuery.class);
        verify(fixture.products).getList(query.capture());
        assertThat(query.getValue().brand()).contains("Acme");
        assertThat(query.getValue().priceGreaterThanOrEqual()).contains(new BigDecimal("10"));
        assertThat(query.getValue().page()).isEqualTo(2);
        assertThat(query.getValue().pageSize()).isEqualTo(5);
        assertThat(query.getValue().sort()).contains(Sort.by(Sort.Direction.DESC, "price"));
    }

    @Test
    void treatsEmptyFilterInputsAsNotSet() throws Exception {
        returnProducts(0, 0, 20);

        html("/ui/products?query=&brand=&category=&priceGreaterThanOrEqual=");

        var query = ArgumentCaptor.forClass(ProductQuery.class);
        verify(fixture.products).getList(query.capture());
        assertThat(query.getValue().query()).isEmpty();
        assertThat(query.getValue().brand()).isEmpty();
        assertThat(query.getValue().priceGreaterThanOrEqual()).isEmpty();
    }

    @Test
    void keepsTheStateInPagingAndSortLinksAndLetsTheUserClearTheFilters() throws Exception {
        returnProducts(30, 1, 10, product("p-11", "Anvil"));

        var html = html("/ui/products?brand=Acme&sort=name,asc&page=1&size=10");

        assertThat(html)
                .contains("rel=\"prev\" href=\"/ui/products?brand=Acme&amp;sort=name,asc&amp;size=10\"")
                .contains("rel=\"next\" href=\"/ui/products?brand=Acme&amp;sort=name,asc&amp;size=10&amp;page=2\"")
                .contains("Page <span>2</span> of <span>3</span>")
                .contains("aria-sort=\"ascending\"")
                .contains("href=\"/ui/products?brand=Acme&amp;sort=name,desc&amp;size=10\"")
                .contains("href=\"/ui/products?sort=name,asc&amp;size=10\">Clear filters");
    }

    @Test
    void omitsThePreviousLinkOnTheFirstPage() throws Exception {
        returnProducts(30, 0, 10, product("p-1", "Anvil"));

        var html = html("/ui/products?size=10");

        assertThat(html).doesNotContain("rel=\"prev\"").contains("rel=\"next\"");
    }

    @Test
    void ignoresSortPropertiesThatTheListCannotSortBy() throws Exception {
        returnProducts(0, 0, 20);

        html("/ui/products?sort=internalNote,asc");

        var query = ArgumentCaptor.forClass(ProductQuery.class);
        verify(fixture.products).getList(query.capture());
        assertThat(query.getValue().sort()).isEmpty();
    }

    @Test
    void capsThePageSize() throws Exception {
        returnProducts(0, 0, 100);

        html("/ui/products?size=100000&page=-4");

        var query = ArgumentCaptor.forClass(ProductQuery.class);
        verify(fixture.products).getList(query.capture());
        assertThat(query.getValue().pageSize()).isEqualTo(Screens.MAX_PAGE_SIZE);
        assertThat(query.getValue().page()).isZero();
    }

    @Test
    void showsAnEmptyStateAndOffersToClearFiltersWhenNothingMatches() throws Exception {
        returnProducts(0, 0, 20);

        assertThat(html("/ui/products")).contains("There is nothing to show yet.").doesNotContain("<table");
        assertThat(html("/ui/products?brand=Nope"))
                .contains("No results match the current filters.")
                .contains("Clear filters");
    }

    @Test
    void escapesValuesAndNeedsNoJavaScript() throws Exception {
        returnProducts(1, 0, 20, product("p-1", "<script>alert(1)</script>"));

        var html = html("/ui/products");

        assertThat(html).contains("&lt;script&gt;alert(1)&lt;/script&gt;").doesNotContain("<script");
    }

    @Test
    void offersAnInputForEveryFilterOperatorWithTheRightWidget() throws Exception {
        when(fixture.articles.getList(any(ArticleQuery.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        var html = html("/ui/articles?status=DRAFT&featured=true&published" + "GreaterThanOrEqual=2024-05-01");

        assertThat(html)
                .contains("name=\"title\"", "contains")
                .contains("name=\"slug\"", "starts with")
                .contains("name=\"author\"", "ends with")
                .contains("name=\"code\"", "matches")
                .contains("name=\"ratingGreaterThan\"", "greater than", "type=\"number\"")
                .contains("name=\"ratingLessThan\"", "less than")
                .contains("name=\"publishedGreaterThanOrEqual\"", "type=\"date\"", "value=\"2024-05-01\"")
                .contains("name=\"publishedLessThanOrEqual\"")
                .contains("<option value=\"DRAFT\" selected=\"selected\">Draft</option>")
                .contains("<option value=\"IN_REVIEW\">In review</option>")
                .contains("<option value=\"true\" selected=\"selected\">Yes</option>");
        var query = ArgumentCaptor.forClass(ArticleQuery.class);
        verify(fixture.articles).getList(query.capture());
        assertThat(query.getValue().status()).contains(Article.Status.DRAFT);
        assertThat(query.getValue().featured()).contains(true);
        assertThat(query.getValue().publishedGreaterThanOrEqual()).contains(LocalDate.of(2024, 5, 1));
    }

    @Test
    void rejectsAFilterValueTheServiceCannotUse() throws Exception {
        var result = fixture.mvc.perform(get("/ui/articles?ratingGreaterThan=many")).andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(400);
        assertThat(content(result)).contains("Invalid request");
    }

    private void returnProducts(long total, int page, int size, Product... products) {
        when(fixture.products.getList(any(ProductQuery.class)))
                .thenReturn(new PageImpl<>(List.of(products), PageRequest.of(page, size), total));
    }

    static Product product(String id, String name) {
        return new Product(Reference.fromId(id), 1, name, "Acme", CATEGORY, new BigDecimal("12.50"), null, "secret");
    }

    private String html(String url) throws Exception {
        var result = fixture.mvc.perform(get(url)).andExpect(status().isOk()).andReturn();
        return content(result);
    }

    private static String content(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
