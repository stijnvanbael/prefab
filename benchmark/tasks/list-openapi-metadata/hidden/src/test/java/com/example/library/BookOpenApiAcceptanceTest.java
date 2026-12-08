package com.example.library;

import be.appify.prefab.test.IntegrationTest;
import benchmark.support.Api;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class BookOpenApiAcceptanceTest {
    @Autowired
    MockMvc mockMvc;

    private Api api() {
        return new Api(mockMvc);
    }

    private <T> T schema(String path) throws Exception {
        return Api.read(api().get("/v3/api-docs").andExpect(status().isOk()),
                "$.components.schemas.BookResponse" + path);
    }

    @Test
    void searchMatchesTitleAndAuthor() throws Exception {
        var api = api();
        api.create("/books", "{\"title\": \"Dune\", \"author\": \"Frank Herbert\", \"pages\": 412}");
        api.create("/books", "{\"title\": \"Emma\", \"author\": \"Jane Austen\", \"pages\": 474}");

        List<String> titles = Api.read(api.get("/books?query=herbert dune").andExpect(status().isOk()),
                "$.content[*].title");

        assertThat(titles).containsExactly("Dune");
    }

    @Test
    void documentNamesTheSearchedProperties() throws Exception {
        assertThat(this.<Boolean>schema(".properties.title['x-prefab-searchable']")).isTrue();
        assertThat(this.<Boolean>schema(".properties.author['x-prefab-searchable']")).isTrue();
    }

    @Test
    void documentNamesTheDefaultSortAndTheTitleField() throws Exception {
        assertThat(this.<String>schema("['x-prefab-default-sort']")).isEqualTo("title,asc");
        assertThat(this.<String>schema("['x-prefab-title-field']")).isEqualTo("title");
    }

    @Test
    void documentGroupsTheListOperationWithTheAggregate() throws Exception {
        assertThat(Api.<String>read(api().get("/v3/api-docs").andExpect(status().isOk()),
                "$.paths['/books'].get['x-prefab-aggregate']")).isEqualTo("Book");
    }
}
