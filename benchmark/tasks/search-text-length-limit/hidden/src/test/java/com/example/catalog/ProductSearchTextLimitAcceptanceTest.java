package com.example.catalog;

import be.appify.prefab.core.problem.BadRequestException;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class ProductSearchTextLimitAcceptanceTest {
    private static final String FIFTY = "a".repeat(50);
    private static final String FIFTY_ONE = "a".repeat(51);

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ProductService productService;

    @BeforeEach
    void createAProduct() throws Exception {
        new Api(mockMvc).create("/products", "{\"name\": \"%s\", \"category\": \"Fruit\", \"price\": 3}"
                .formatted(FIFTY));
    }

    @Test
    void filtersStillWorkWithinTheLimit() throws Exception {
        List<String> names = Api.read(new Api(mockMvc).get("/products?name=aaa&category=Fruit")
                .andExpect(status().isOk()), "$.content[*].name");

        assertThat(names).containsExactly(FIFTY);
    }

    @Test
    void aTextOfExactlyFiftyCharactersIsAccepted() throws Exception {
        new Api(mockMvc).get("/products?name=" + FIFTY).andExpect(status().isOk());
        new Api(mockMvc).get("/products?category=" + FIFTY).andExpect(status().isOk());
    }

    @Test
    void aLongerNameIsRejectedWithBadRequest() throws Exception {
        new Api(mockMvc).get("/products?name=" + FIFTY_ONE).andExpect(status().isBadRequest());
    }

    @Test
    void aLongerCategoryIsRejectedWithBadRequest() throws Exception {
        new Api(mockMvc).get("/products?category=" + FIFTY_ONE).andExpect(status().isBadRequest());
    }

    @Test
    void theServiceAppliesTheSameLimit() {
        var request = PageRequest.of(0, 10);

        assertThat(productService.getList(request, FIFTY, FIFTY).getContent()).isEmpty();
        assertThatThrownBy(() -> productService.getList(request, FIFTY_ONE, null))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> productService.getList(request, null, FIFTY_ONE))
                .isInstanceOf(BadRequestException.class);
    }
}
