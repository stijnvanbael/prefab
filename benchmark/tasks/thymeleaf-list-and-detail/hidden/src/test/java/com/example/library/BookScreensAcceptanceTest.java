package com.example.library;

import be.appify.prefab.test.IntegrationTest;
import benchmark.support.Api;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class BookScreensAcceptanceTest {
    @Autowired
    MockMvc mockMvc;

    private String html(String url, int expectedStatus, Object... uriVariables) throws Exception {
        var result = mockMvc.perform(get(url, uriVariables).accept("text/html"))
                .andExpect(status().is(expectedStatus)).andReturn();
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String createBook(String title, String author) throws Exception {
        return new Api(mockMvc).create("/books", """
                {"title": "%s", "author": "%s", "pages": 320, "internalNote": "shelf B7, water damage",
                 "staffMemo": "staff-only note", "price": 1234.50, "publishedOn": "2026-12-31",
                 "status": "PUBLISHED"}
                """.formatted(title, author));
    }

    @Test
    void listsBooksAsAPageWithLinksToTheirDetailPages() throws Exception {
        var id = createBook("A Wizard of Earthsea", "Le Guin");

        var page = html("/ui/books", 200);

        assertThat(page).contains("A Wizard of Earthsea", "Le Guin").contains("/ui/books/" + id);
    }

    @Test
    void filtersByAuthorAndKeepsTheFilterInTheForm() throws Exception {
        createBook("The Dispossessed", "Le Guin Filter");
        createBook("The Hobbit", "Tolkien Filter");

        var page = html("/ui/books?author={author}", 200, "Tolkien Filter");

        assertThat(page).contains("The Hobbit").doesNotContain("The Dispossessed");
        assertThat(page).contains("name=\"author\"").contains("Tolkien Filter");
    }

    @Test
    void showsTheDetailsOfOneBook() throws Exception {
        var id = createBook("Dune", "Herbert");

        var page = html("/ui/books/" + id, 200);

        assertThat(page).contains("Dune", "Herbert", "320");
    }

    @Test
    void neverShowsTheInternalNote() throws Exception {
        var id = createBook("Solaris", "Lem");

        assertThat(html("/ui/books", 200)).doesNotContain("water damage");
        assertThat(html("/ui/books/" + id, 200)).doesNotContain("water damage");
        new Api(mockMvc).get("/books/{id}", id).andExpect(status().isOk())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).doesNotContain("water damage"));
    }

    @Test
    void localizesLabelsHelpAndEnumChoicesForTheRequestLocale() throws Exception {
        createBook("A Wizard of Earthsea", "Le Guin");

        var list = mockMvc.perform(get("/ui/books").locale(Locale.GERMANY).accept("text/html"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        var form = mockMvc.perform(get("/ui/books/new").locale(Locale.GERMANY).accept("text/html"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(list).contains("Buchtitel");
        assertThat(form).contains("Buchtitel", "Der Titel im Katalog", "Veröffentlicht");
    }

    @Test
    void appliesScreenOnlyVisibilityAndLocaleFormattingWithoutChangingRestResponses() throws Exception {
        var id = createBook("Dune", "Herbert");

        var list = mockMvc.perform(get("/ui/books").locale(Locale.GERMANY).accept("text/html"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        var detail = mockMvc.perform(get("/ui/books/" + id).locale(Locale.GERMANY).accept("text/html"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(list.indexOf("Preis")).isLessThan(list.indexOf("Buchtitel"));
        assertThat(list).contains("1.234,50").doesNotContain("staff-only note");
        assertThat(detail).contains("1.234,50", "31.12.2026").doesNotContain("staff-only note");
        new Api(mockMvc).get("/books/{id}", id).andExpect(status().isOk())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString())
                        .contains("staffMemo").contains("staff-only note")
                        .doesNotContain("internalNote"));
    }

    @Test
    void answersNotFoundWithAPageForAnUnknownBook() throws Exception {
        var page = html("/ui/books/does-not-exist", 404);

        assertThat(page.toLowerCase()).contains("not found");
    }

    @Test
    void worksWithoutJavaScript() throws Exception {
        createBook("Neuromancer", "Gibson");

        assertThat(html("/ui/books", 200)).doesNotContain("<script");
    }
}
