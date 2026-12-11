package com.example.catalog;

import be.appify.prefab.test.IntegrationTest;
import benchmark.support.Api;
import com.example.catalog.application.ProductService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class ProductPageLimitAcceptanceTest {
    @Autowired
    MockMvc mockMvc;

    @Autowired
    ProductService productService;

    @BeforeEach
    void createThirtyProducts() throws Exception {
        var api = new Api(mockMvc);
        for (var number = 1; number <= 30; number++) {
            api.create("/products", "{\"name\": \"Product %02d\", \"category\": \"Fruit\", \"price\": %d}"
                    .formatted(number, number));
        }
    }

    @Test
    void aPageOverTheLimitIsCutOffAtTwentyFiveProducts() throws Exception {
        var response = new Api(mockMvc).get("/products?size=1000").andExpect(status().isOk());

        List<String> names = Api.read(response, "$.content[*].name");
        assertThat(names).hasSize(25).startsWith("Product 01").endsWith("Product 25");
        List<Integer> total = Api.read(response, "$..totalElements");
        assertThat(total).first().isEqualTo(30);
    }

    @Test
    void aPageUnderTheLimitIsReturnedAsRequested() throws Exception {
        List<String> names = Api.read(new Api(mockMvc).get("/products?page=1&size=10"), "$.content[*].name");

        assertThat(names).hasSize(10).startsWith("Product 11");
    }

    @Test
    void theServiceAppliesTheSameLimitAndDefaultSort() {
        var page = productService.getList(PageRequest.of(0, 1000));

        assertThat(page.getContent()).hasSize(25);
        assertThat(page.getContent().getFirst().name()).isEqualTo("Product 01");
    }
}
