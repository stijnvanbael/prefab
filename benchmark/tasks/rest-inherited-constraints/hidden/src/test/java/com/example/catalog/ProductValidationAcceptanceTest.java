package com.example.catalog;

import be.appify.prefab.test.IntegrationTest;
import benchmark.support.Api;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class ProductValidationAcceptanceTest {
    private static final String LONG_NAME = "x".repeat(61);

    @Autowired
    MockMvc mockMvc;

    @Test
    void validProductIsCreatedAndUpdated() throws Exception {
        var api = new Api(mockMvc);
        var id = api.create("/products", "{\"name\": \"Grinder\", \"price\": 49.90}");

        api.put("/products/{id}", "{\"name\": \"Burr grinder\", \"price\": 59.90}", id)
                .andExpect(status().isOk());

        api.get("/products/{id}", id)
                .andExpect(jsonPath("$.name").value("Burr grinder"))
                .andExpect(jsonPath("$.price").value(59.90));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"price\": 10}",
            "{\"name\": \"  \", \"price\": 10}",
            "{\"name\": \"Grinder\"}",
            "{\"name\": \"Grinder\", \"price\": 0}",
            "{\"name\": \"Grinder\", \"price\": -1}",
            "{\"name\": \"Grinder\", \"price\": 10.005}"
    })
    void invalidProductIsRejectedOnCreate(String body) throws Exception {
        new Api(mockMvc).post("/products", body).andExpect(status().isBadRequest());
    }

    @Test
    void tooLongNameIsRejectedOnCreate() throws Exception {
        new Api(mockMvc).post("/products", "{\"name\": \"" + LONG_NAME + "\", \"price\": 10}")
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"name\": \" \", \"price\": 10}",
            "{\"name\": \"Grinder\", \"price\": -1}",
            "{\"name\": \"Grinder\", \"price\": 10.005}"
    })
    void invalidUpdateIsRejectedAndKeepsTheProduct(String body) throws Exception {
        var api = new Api(mockMvc);
        var id = api.create("/products", "{\"name\": \"Grinder\", \"price\": 49.90}");

        api.put("/products/{id}", body, id).andExpect(status().isBadRequest());

        api.get("/products/{id}", id).andExpect(jsonPath("$.name").value("Grinder"));
    }

    @Test
    void tooLongNameIsRejectedOnUpdate() throws Exception {
        var api = new Api(mockMvc);
        var id = api.create("/products", "{\"name\": \"Grinder\", \"price\": 49.90}");

        api.put("/products/{id}", "{\"name\": \"" + LONG_NAME + "\", \"price\": 10}", id)
                .andExpect(status().isBadRequest());
    }
}
