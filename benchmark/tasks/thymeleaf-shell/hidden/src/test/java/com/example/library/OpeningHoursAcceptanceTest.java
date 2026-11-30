package com.example.library;

import be.appify.prefab.test.IntegrationTest;
import benchmark.support.Api;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class OpeningHoursAcceptanceTest {
    @Autowired
    MockMvc mockMvc;

    private String html(String url) throws Exception {
        var result = mockMvc.perform(get(url).accept("text/html")).andExpect(status().isOk()).andReturn();
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    void showsTheOpeningHours() throws Exception {
        var page = html("/ui/opening-hours");

        assertThat(page).contains("<h1>Opening hours</h1>", "Monday to Friday, 09:00 - 17:00");
        assertThat(page).doesNotContain("<script");
    }

    @Test
    void usesTheSameHeaderAndMenuAsTheBookScreens() throws Exception {
        var page = html("/ui/opening-hours");
        var books = html("/ui/books");

        assertThat(page).contains("href=\"/ui/books\"", "href=\"#main\"");
        assertThat(books).contains("href=\"#main\"");
    }

    @Test
    void linksTheOpeningHoursFromEveryBookScreen() throws Exception {
        var id = new Api(mockMvc).create("/books", """
                {"title": "A Wizard of Earthsea", "author": "Le Guin", "pages": 320, "internalNote": "shelf B7"}
                """);

        assertThat(html("/ui/books")).contains("href=\"/ui/opening-hours\"");
        assertThat(html("/ui/books/" + id)).contains("href=\"/ui/opening-hours\"");
        assertThat(html("/ui/opening-hours")).contains("href=\"/ui/opening-hours\"");
    }

    @Test
    void listsThePagesOnTheStartPage() throws Exception {
        assertThat(html("/ui")).contains("href=\"/ui/books\"", "href=\"/ui/opening-hours\"");
    }

    @Test
    void showsTheWayBackToTheListAsBreadcrumbsOnABookPage() throws Exception {
        var id = new Api(mockMvc).create("/books", """
                {"title": "The Dispossessed", "author": "Le Guin", "pages": 400, "internalNote": "n/a"}
                """);

        assertThat(html("/ui/books/" + id)).contains("aria-label=\"Breadcrumb\"", "href=\"/ui/books\"");
    }
}
