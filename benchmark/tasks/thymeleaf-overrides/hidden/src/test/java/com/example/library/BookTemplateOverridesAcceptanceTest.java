package com.example.library;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import be.appify.prefab.test.IntegrationTest;
import benchmark.support.Api;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class BookTemplateOverridesAcceptanceTest {
    @Autowired
    MockMvc mockMvc;

    @Test
    void appliesNamedFragmentFieldAndTypeOverrides() throws Exception {
        var id = new Api(mockMvc).create("/books", """
                {"title": "The Dispossessed", "author": "Ursula Le Guin", "pages": 341}
                """);

        var page = mockMvc.perform(get("/ui/books/" + id).accept("text/html"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        assertThat(page).contains("class=\"catalog-book-heading\"", "Catalog entry:", "<span>Book</span>")
                .contains("class=\"catalog-book-title\"", "The Dispossessed")
                .contains("class=\"catalog-string-value\"", "Ursula Le Guin")
                .contains("341");
    }
}
