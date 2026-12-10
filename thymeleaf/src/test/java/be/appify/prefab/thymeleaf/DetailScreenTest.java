package be.appify.prefab.thymeleaf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import be.appify.prefab.core.domain.Binary;
import be.appify.prefab.core.logging.LogCapture;
import be.appify.prefab.core.service.Reference;
import be.appify.prefab.thymeleaf.fixture.Category;
import be.appify.prefab.thymeleaf.fixture.Product;
import be.appify.prefab.thymeleaf.fixture.ProductSummary;
import be.appify.prefab.thymeleaf.fixture.ProductVariant;
import be.appify.prefab.thymeleaf.fixture.application.CategoryQuery;
import be.appify.prefab.thymeleaf.fixture.application.ProductQuery;
import be.appify.prefab.thymeleaf.fixture.application.ProductVariantQuery;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.web.servlet.MvcResult;

class DetailScreenTest {
    private ScreenFixture fixture;

    @BeforeEach
    void setUp() {
        fixture = new ScreenFixture();
        when(fixture.variants.getList(any(ProductVariantQuery.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 5), 0));
    }

    @Test
    void rendersEveryResponseFieldButNeverTheOmittedOnes() throws Exception {
        when(fixture.products.getById("p-1")).thenReturn(Optional.of(product(null)));

        var result = perform("/ui/products/p-1");

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(content(result))
                .contains("<h1 class=\"custom-product-heading\">Product</h1>")
                .contains("<dt>Name</dt>", "Anvil", "<dt>Brand</dt>", "Acme", "<dt>Price</dt>", "12.50",
                        "<dt>Version</dt>", "<dt>Id</dt>", "class=\"custom-product-name\"",
                        "class=\"custom-text-widget\"", "class=\"custom-number-widget\"")
                .doesNotContain("Internal note", "secret");
    }

    @Test
    void linksReferencesToTheScreenOfTheReferencedAggregate() throws Exception {
        when(fixture.products.getById("p-1")).thenReturn(Optional.of(product(null)));

        assertThat(content(perform("/ui/products/p-1")))
                .contains("<a href=\"/ui/categories/cat-1\">cat-1</a>")
                .contains("href=\"/ui/products\"");
    }

    @Test
    void offersTheDownloadOfABinaryFieldAndShowsAnEmptyOneAsNoValue(@TempDir Path directory) throws Exception {
        var file = Files.writeString(directory.resolve("anvil.png"), "png-bytes");
        when(fixture.products.getById("p-1")).thenReturn(Optional.of(
                product(Binary.of("anvil.png", "image/png", file))));
        when(fixture.products.getById("p-2")).thenReturn(Optional.of(product(null)));

        assertThat(content(perform("/ui/products/p-1")))
                .contains("<a href=\"/ui/products/p-1/image\" download>anvil.png</a>");
        assertThat(content(perform("/ui/products/p-2"))).contains("No value");
    }

    @Test
    void downloadsTheBinaryThroughTheGeneratedService(@TempDir Path directory) throws Exception {
        var file = Files.writeString(directory.resolve("anvil.png"), "png-bytes");
        when(fixture.products.getById("p-1")).thenReturn(Optional.of(
                product(Binary.of("anvil.png", "image/png", file))));

        var result = perform("/ui/products/p-1/image");

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(result.getResponse().getContentType()).isEqualTo("image/png");
        assertThat(result.getResponse().getHeader("Content-Disposition")).contains("anvil.png");
        assertThat(result.getResponse().getContentAsString()).isEqualTo("png-bytes");
    }

    @Test
    void listsTheChildrenOfAParentOnItsDetailScreenAndLinksToThem() throws Exception {
        when(fixture.products.getById("p-1")).thenReturn(Optional.of(product(null)));
        when(fixture.variants.getList(any(ProductVariantQuery.class))).thenReturn(new PageImpl<>(
                List.of(variant("v-1", "SKU-1"), variant("v-2", "SKU-2")), PageRequest.of(0, 5), 7));

        var html = content(perform("/ui/products/p-1"));

        assertThat(html)
                .contains("<h2", "Product variants")
                .contains("<a href=\"/ui/products/p-1/product-variants/v-1\">", "SKU-1")
                .contains("<a href=\"/ui/products/p-1/product-variants/v-2\">", "SKU-2")
                .contains("href=\"/ui/products/p-1/product-variants\"", "View all", ">7<");
    }

    @Test
    void scopesTheChildListToItsParent() throws Exception {
        when(fixture.products.getById("p-1")).thenReturn(Optional.of(product(null)));

        perform("/ui/products/p-1");

        var query = ArgumentCaptor.forClass(ProductVariantQuery.class);
        verify(fixture.variants).getList(query.capture());
        assertThat(query.getValue().productId()).contains("p-1");
        assertThat(query.getValue().pageSize()).isEqualTo(Screens.CHILD_PAGE_SIZE);
    }

    @Test
    void navigatesBackToTheParentFromAChildScreens() throws Exception {
        when(fixture.variants.belongsToParent("p-1", "v-1")).thenReturn(true);
        when(fixture.variants.getById("v-1")).thenReturn(Optional.of(variant("v-1", "SKU-1")));
        when(fixture.variants.getList(any(ProductVariantQuery.class))).thenReturn(new PageImpl<>(
                List.of(variant("v-1", "SKU-1")), PageRequest.of(0, 20), 1));

        assertThat(content(perform("/ui/products/p-1/product-variants/v-1")))
                .contains("<h1>Product variant</h1>")
                .contains("<a href=\"/ui/products/p-1\">Product</a>")
                .contains("<a href=\"/ui/products/p-1/product-variants\">Product variants</a>");
        assertThat(content(perform("/ui/products/p-1/product-variants")))
                .contains("<a href=\"/ui/products/p-1\">Product</a>")
                .contains("<a href=\"/ui/products/p-1/product-variants/v-1\">");
    }

    @Test
    void answersNotFoundForAChildThatBelongsToAnotherParent() throws Exception {
        when(fixture.variants.belongsToParent("p-2", "v-1")).thenReturn(false);
        when(fixture.variants.getById("v-1")).thenReturn(Optional.of(variant("v-1", "SKU-1")));

        var result = perform("/ui/products/p-2/product-variants/v-1");

        assertThat(result.getResponse().getStatus()).isEqualTo(404);
        assertThat(content(result)).contains("Not found").doesNotContain("SKU-1");
    }

    @Test
    void rendersANotFoundScreenWithStatus404() throws Exception {
        when(fixture.products.getById(anyString())).thenReturn(Optional.empty());

        var result = perform("/ui/products/unknown");

        assertThat(result.getResponse().getStatus()).isEqualTo(404);
        assertThat(content(result)).contains("<h1>Not found</h1>", "role=\"alert\"", "Status <span>404</span>");
    }

    @Test
    void rendersAnErrorScreenWithoutRevealingTheCauseOfAnUnexpectedFailure() throws Exception {
        when(fixture.products.getById("p-1")).thenThrow(new IllegalStateException("jdbc:postgresql://secret-host"));

        try (var log = LogCapture.of(ScreenExceptionHandler.class)) {
            var result = perform("/ui/products/p-1");

            assertThat(result.getResponse().getStatus()).isEqualTo(500);
            assertThat(content(result)).contains("Something went wrong").doesNotContain("secret-host");
            assertThat(log.messages()).containsExactly("Screen request failed");
        }
    }

    @Test
    void rendersAListOfAnAggregateWithoutAnyScript() throws Exception {
        when(fixture.products.getById("p-1")).thenReturn(Optional.of(product(null)));

        assertThat(content(perform("/ui/products/p-1"))).doesNotContain("<script").doesNotContain("onclick");
    }

    @Test
    void rendersAViewListAndDetailOfItsOwn() throws Exception {
        when(fixture.summaries.getList(any(), any(), any(), any(), any(), any(), any())).thenReturn(new PageImpl<>(
                List.of(new ProductSummary(product(null))),
                PageRequest.of(0, 20), 1));
        when(fixture.summaries.getById(anyString(), any())).thenReturn(Optional.of(
                new ProductSummary(product(null))));

        assertThat(content(perform("/ui/product-summaries")))
                .contains("<h1>Product summaries</h1>")
                .contains("<a href=\"/ui/products/p-1\">p-1</a>", "Anvil");
        assertThat(content(perform("/ui/product-summaries/p-1"))).contains("<h1>Product summary</h1>", "12.50");
    }

    @Test
    void anApplicationTemplateReplacesTheScreenOfOneTypeAndLeavesTheOthersAlone() throws Exception {
        when(fixture.categories.getList(any(CategoryQuery.class))).thenReturn(new PageImpl<>(
                List.of(new Category(Reference.fromId("c-1"), 0, "Tools")), PageRequest.of(0, 20), 1));
        when(fixture.products.getList(any(ProductQuery.class))).thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        assertThat(content(perform("/ui/categories"))).contains("custom-categories", "Our categories", "Tools");
        assertThat(content(perform("/ui/products"))).contains("<h1>Products</h1>").doesNotContain("custom-");
    }

    private static Product product(Binary image) {
        return new Product(Reference.fromId("p-1"), 3, "Anvil", "Acme", Reference.fromId("cat-1"),
                new BigDecimal("12.50"), image, "secret");
    }

    private static ProductVariant variant(String id, String sku) {
        return new ProductVariant(Reference.fromId(id), 0, Reference.fromId("p-1"), sku, "Label " + sku);
    }

    private MvcResult perform(String url) throws Exception {
        return fixture.mvc.perform(get(url)).andReturn();
    }

    private static String content(MvcResult result) throws IOException {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
