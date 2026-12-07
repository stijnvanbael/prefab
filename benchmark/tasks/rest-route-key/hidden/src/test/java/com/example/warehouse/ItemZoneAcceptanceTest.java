package com.example.warehouse;

import be.appify.prefab.test.IntegrationTest;
import benchmark.support.Api;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class ItemZoneAcceptanceTest {
    @Autowired
    MockMvc mockMvc;

    @Test
    void createTakesTheZoneFromTheUrl() throws Exception {
        var api = new Api(mockMvc);

        var id = api.create("/items/{zone}", "{\"name\": \"bolt\"}", "A1");

        api.get("/items/{id}", id)
                .andExpect(jsonPath("$.name").value("bolt"))
                .andExpect(jsonPath("$.zone").value("A1"));
    }

    @Test
    void moveChangesTheZone() throws Exception {
        var api = new Api(mockMvc);
        var id = api.create("/items/{zone}", "{\"name\": \"bolt\"}", "A1");

        api.put("/items/{id}/move/{zone}", "{}", id, "B2").andExpect(status().isOk());

        api.get("/items/{id}", id).andExpect(jsonPath("$.zone").value("B2"));
    }
}
