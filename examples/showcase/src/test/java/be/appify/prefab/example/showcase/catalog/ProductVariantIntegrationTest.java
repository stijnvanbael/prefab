package be.appify.prefab.example.showcase.catalog;

import be.appify.prefab.core.problem.NotFoundException;
import be.appify.prefab.example.showcase.catalog.application.ProductVariantRelabelRequest;
import be.appify.prefab.example.showcase.catalog.application.ProductVariantService;
import be.appify.prefab.example.showcase.catalog.infrastructure.http.ProductVariantResponse;
import be.appify.prefab.test.IntegrationTest;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** {@code @Parent}: variants are a nested resource of their product, {@code /products/{productId}/product-variants}. */
@IntegrationTest
class ProductVariantIntegrationTest {

    @Autowired
    ProductVariantClient variants;

    @Autowired
    ProductClient products;

    @Autowired
    CategoryClient categories;

    @Autowired
    ProductVariantService service;

    @Autowired
    MockMvc mockMvc;

    String kettle;
    String grinder;

    @BeforeEach
    void createProducts() throws Exception {
        var coffee = categories.createCategory("Coffee");
        kettle = products.createProduct("Kettle", null, "Pressly", coffee, BigDecimal.TEN);
        grinder = products.createProduct("Grinder", null, "Brewtech", coffee, BigDecimal.TEN);
    }

    @Test
    void createProductVariant_givenProduct_canBeRetrievedUnderThatProduct() throws Exception {
        var variantId = variants.createProductVariant(kettle, "KET-BLK", "Black");

        var variant = variants.getProductVariantById(variantId, kettle);

        assertThat(variant.product().id()).isEqualTo(kettle);
        assertThat(variant.sku()).isEqualTo("KET-BLK");
        assertThat(variant.label()).isEqualTo("Black");
    }

    @Test
    void findProductVariants_givenProduct_listsOnlyItsVariants() throws Exception {
        variants.createProductVariant(kettle, "KET-WHT", "White");
        variants.createProductVariant(kettle, "KET-BLK", "Black");
        variants.createProductVariant(grinder, "GRI-STD", "Standard");

        var kettleVariants = variants.findProductVariants(Pageable.unpaged(), kettle);

        assertThat(kettleVariants.content()).extracting(ProductVariantResponse::sku)
                .containsExactly("KET-BLK", "KET-WHT");
    }

    @Test
    void getProductVariant_givenOtherProduct_isNotFound() throws Exception {
        var variantId = variants.createProductVariant(kettle, "KET-BLK", "Black");

        mockMvc.perform(get("/products/{productId}/product-variants/{id}", grinder, variantId)
                        .with(user("test")))
                .andExpect(status().isNotFound());
    }

    @Test
    void relabel_givenParent_changesTheLabel() throws Exception {
        var variantId = variants.createProductVariant(kettle, "KET-BLK", "Black");

        variants.relabel(variantId, kettle, "Matte black");

        assertThat(variants.getProductVariantById(variantId, kettle).label()).isEqualTo("Matte black");
    }

    @Test
    void relabel_givenOtherProduct_isNotFoundAndLeavesTheVariantUnchanged() throws Exception {
        var variantId = variants.createProductVariant(kettle, "KET-BLK", "Black");

        mockMvc.perform(put("/products/{productId}/product-variants/{id}", grinder, variantId)
                        .with(user("test"))
                        .contentType("application/json")
                        .content("{\"label\":\"Hijacked\"}"))
                .andExpect(status().isNotFound());

        assertThat(variants.getProductVariantById(variantId, kettle).label()).isEqualTo("Black");
    }

    @Test
    void deleteProductVariant_givenParent_removesTheVariant() throws Exception {
        var variantId = variants.createProductVariant(kettle, "KET-BLK", "Black");

        variants.deleteProductVariant(variantId, kettle);

        mockMvc.perform(get("/products/{productId}/product-variants/{id}", kettle, variantId)
                        .with(user("test")))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteProductVariant_givenOtherProduct_isNotFoundAndKeepsTheVariant() throws Exception {
        var variantId = variants.createProductVariant(kettle, "KET-BLK", "Black");

        mockMvc.perform(delete("/products/{productId}/product-variants/{id}", grinder, variantId)
                        .with(user("test")))
                .andExpect(status().isNotFound());

        assertThat(variants.getProductVariantById(variantId, kettle).sku()).isEqualTo("KET-BLK");
    }

    @Test
    void service_getById_givenParent_returnsTheVariant() throws Exception {
        var variantId = variants.createProductVariant(kettle, "KET-BLK", "Black");

        assertThat(service.getById(kettle, variantId)).isPresent();
    }

    @Test
    void service_getById_givenOtherProduct_isEmpty() throws Exception {
        var variantId = variants.createProductVariant(kettle, "KET-BLK", "Black");

        assertThat(service.getById(grinder, variantId)).isEmpty();
        assertThat(service.getById(variantId)).isPresent();
    }

    @Test
    void service_relabel_givenOtherProduct_isEmptyAndLeavesTheVariantUnchanged() throws Exception {
        var variantId = variants.createProductVariant(kettle, "KET-BLK", "Black");

        var result = service.relabel(grinder, variantId, new ProductVariantRelabelRequest("Hijacked"));

        assertThat(result).isEmpty();
        assertThat(variants.getProductVariantById(variantId, kettle).label()).isEqualTo("Black");
    }

    @Test
    void service_delete_givenOtherProduct_throwsNotFoundAndKeepsTheVariant() throws Exception {
        var variantId = variants.createProductVariant(kettle, "KET-BLK", "Black");

        assertThatThrownBy(() -> service.delete(grinder, variantId)).isInstanceOf(NotFoundException.class);

        assertThat(service.getById(kettle, variantId)).isPresent();
    }
}
