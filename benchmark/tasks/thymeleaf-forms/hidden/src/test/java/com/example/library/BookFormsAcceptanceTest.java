package com.example.library;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import be.appify.prefab.test.IntegrationTest;
import benchmark.support.Api;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
class BookFormsAcceptanceTest {
    @Autowired
    MockMvc mockMvc;

    private MvcResult html(String url, int expectedStatus) throws Exception {
        return mockMvc.perform(get(url).accept("text/html").with(user("librarian").roles("CATALOG_READER", "LIBRARIAN")))
                .andExpect(status().is(expectedStatus)).andReturn();
    }

    private static String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private MvcResult submit(String url, String... nameValues) throws Exception {
        var request = post(url).accept("text/html").with(user("librarian").roles("CATALOG_READER", "LIBRARIAN"))
                .with(csrf());
        for (var i = 0; i < nameValues.length; i += 2) {
            request.param(nameValues[i], nameValues[i + 1]);
        }
        return mockMvc.perform(request).andReturn();
    }

    private String createBook(String title) throws Exception {
        return new Api(mockMvc).with(user("librarian").roles("CATALOG_READER", "LIBRARIAN")).create(
                "/books", """
                        {"title": "%s", "author": "Le Guin", "pages": 320, "internalNote": "shelf B7, water damage"}
                        """.formatted(title));
    }

    @Test
    void hidesLibrarianControlsAndRejectsLibrarianRoutesForReaders() throws Exception {
        var list = mockMvc.perform(get("/ui/books").accept("text/html").with(user("reader").roles("CATALOG_READER")))
                .andExpect(status().isOk()).andReturn();
        assertThat(body(list)).doesNotContain("/ui/books/new");

        var id = createBook("Reader-visible");
        var detail = mockMvc.perform(get("/ui/books/" + id).accept("text/html")
                                .with(user("reader").roles("CATALOG_READER")))
                        .andExpect(status().isOk()).andReturn();
        assertThat(body(detail)).doesNotContain("/revise", "/withdraw", "/delete");

        mockMvc.perform(get("/ui/books/new").accept("text/html").with(user("reader").roles("CATALOG_READER")))
                        .andExpect(status().isForbidden());
        mockMvc.perform(get("/ui/books/" + id + "/revise").accept("text/html")
                                .with(user("reader").roles("CATALOG_READER")))
                        .andExpect(status().isForbidden());
        mockMvc.perform(get("/ui/books/" + id + "/delete").accept("text/html")
                                .with(user("reader").roles("CATALOG_READER")))
                        .andExpect(status().isForbidden());
        mockMvc.perform(post("/ui/books/new").with(user("reader").roles("CATALOG_READER")).with(csrf())
                        .param("title", "Unauthorized").param("author", "Reader").param("pages", "1"))
                        .andExpect(status().isForbidden());
        mockMvc.perform(post("/ui/books/" + id + "/withdraw")
                                .with(user("reader").roles("CATALOG_READER")).with(csrf()))
                        .andExpect(status().isForbidden());
    }

    @Test
    void offersAFormThatListsTheFieldsOfANewBook() throws Exception {
        var page = body(html("/ui/books/new", 200));

        assertThat(page).contains("name=\"title\"", "name=\"author\"", "name=\"pages\"", "name=\"_csrf\"")
                .contains("method=\"post\"");
        assertThat(page).doesNotContain("<script");
    }

    @Test
    void linksTheListOfBooksToTheFormThatAddsOne() throws Exception {
        assertThat(body(html("/ui/books", 200))).contains("/ui/books/new");
    }

    @Test
    void createsABookAndShowsItsPageWithAMessage() throws Exception {
        var result = submit("/ui/books/new", "title", "The Left Hand of Darkness", "author", "Le Guin", "pages", "304");

        assertThat(result.getResponse().getStatus()).isEqualTo(302);
        var location = result.getResponse().getRedirectedUrl();
        assertThat(location).startsWith("/ui/books/");
        var page = body(mockMvc.perform(get(location).accept("text/html").flashAttrs(result.getFlashMap()))
                .andExpect(status().isOk()).andReturn());
        assertThat(page).contains("The Left Hand of Darkness", "created");
    }

    @Test
    void showsEveryProblemNextToItsFieldAndKeepsWhatWasTyped() throws Exception {
        var result = submit("/ui/books/new", "title", "", "author", "Hamilton", "pages", "0");

        assertThat(result.getResponse().getStatus()).isEqualTo(422);
        var page = body(result);
        assertThat(page).contains("value=\"Hamilton\"").contains("value=\"0\"").contains("must not be blank");
        assertThat(page).contains("must be greater than or equal to 1");
        assertThat(body(html("/ui/books", 200))).doesNotContain("Hamilton");
    }

    @Test
    void rejectsATitleThatIsTooLong() throws Exception {
        var result = submit("/ui/books/new", "title", "x".repeat(81), "author", "Hamilton", "pages", "5");

        assertThat(result.getResponse().getStatus()).isEqualTo(422);
        assertThat(body(result)).contains("size must be between 0 and 80");
    }

    @Test
    void startsTheEditFormWithTheCurrentValuesAndSavesChanges() throws Exception {
        var id = createBook("Dune");

        var form = body(html("/ui/books/" + id + "/revise", 200));
        assertThat(form).contains("value=\"Dune\"", "value=\"320\"", "name=\"_csrf\"")
                .doesNotContain("water damage");

        var result = submit("/ui/books/" + id + "/revise", "title", "Dune Messiah", "pages", "256");
        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/ui/books/" + id);
        assertThat(body(html("/ui/books/" + id, 200))).contains("Dune Messiah", "256");
    }

    @Test
    void marksABookAsWithdrawnWithOneButton() throws Exception {
        var id = createBook("Solaris");

        assertThat(body(html("/ui/books/" + id, 200))).contains("/ui/books/" + id + "/withdraw");
        var result = submit("/ui/books/" + id + "/withdraw");

        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/ui/books/" + id);
        new Api(mockMvc).with(user("librarian").roles("CATALOG_READER", "LIBRARIAN"))
                .get("/books/{id}", id).andExpect(status().isOk());
    }

    @Test
    void asksForConfirmationBeforeDeletingABook() throws Exception {
        var id = createBook("Neuromancer");

        assertThat(body(html("/ui/books/" + id, 200))).contains("/ui/books/" + id + "/delete");
        assertThat(body(html("/ui/books/" + id + "/delete", 200))).contains("method=\"post\"", "name=\"_csrf\"");
        html("/ui/books/" + id, 200);

        var result = submit("/ui/books/" + id + "/delete");

        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/ui/books");
        html("/ui/books/" + id, 404);
    }

    @Test
    void acceptsTheInternalNoteFromTheFormButNeverShowsItAgain() throws Exception {
        var result = submit(
                "/ui/books/new", "title", "Ubik", "author", "Dick", "pages", "200",
                "internalNote", "shelf C2, torn cover");
        var location = result.getResponse().getRedirectedUrl();

        assertThat(body(html(location, 200))).doesNotContain("torn cover");
        assertThat(body(html("/ui/books", 200))).doesNotContain("torn cover");
        assertThat(body(html(location + "/revise", 200))).doesNotContain("torn cover");
    }

    @Test
    void neverShowsTheInternalNoteOnAnyPage() throws Exception {
        var id = createBook("Hyperion");

        assertThat(body(html("/ui/books/" + id, 200))).doesNotContain("water damage");
        assertThat(body(html("/ui/books/" + id + "/revise", 200))).doesNotContain("water damage");
    }
}
