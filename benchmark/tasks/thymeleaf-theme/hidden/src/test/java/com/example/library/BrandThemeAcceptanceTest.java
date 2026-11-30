package com.example.library;

import be.appify.prefab.test.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class BrandThemeAcceptanceTest {
    private static final Pattern STYLESHEET = Pattern.compile("<link[^>]*rel=\"stylesheet\"[^>]*href=\"([^\"]+)\"");

    @Autowired
    MockMvc mockMvc;

    private String fetch(String url) throws Exception {
        var result = mockMvc.perform(get(url)).andExpect(status().isOk()).andReturn();
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private List<String> stylesheets(String page) {
        var matcher = STYLESHEET.matcher(page);
        var found = new ArrayList<String>();
        while (matcher.find()) {
            found.add(matcher.group(1));
        }
        return found;
    }

    @Test
    void servesTheBrandStylesheet() throws Exception {
        var css = fetch("/css/brand.css");

        assertThat(css).contains("#7a1f5c", "#e8a6d0", "prefers-color-scheme: dark");
    }

    @Test
    void linksTheBrandStylesheetOnEveryScreenAfterThoseOfPrefab() throws Exception {
        for (var url : List.of("/ui", "/ui/books")) {
            var links = stylesheets(fetch(url));

            assertThat(links).as(url).contains("/css/brand.css");
            assertThat(links).as(url).anyMatch(link -> link.endsWith("tokens.css"))
                    .anyMatch(link -> link.endsWith("components.css"));
            assertThat(links.indexOf("/css/brand.css")).as(url)
                    .isGreaterThan(links.indexOf(links.stream().filter(link -> link.endsWith("tokens.css")).findFirst().orElseThrow()));
        }
    }

    @Test
    void keepsPrefabsOwnStylesheetsServed() throws Exception {
        for (var link : stylesheets(fetch("/ui/books"))) {
            assertThat(fetch(link)).as(link).isNotBlank();
        }
    }

    @Test
    void stylesNothingInline() throws Exception {
        for (var url : List.of("/ui", "/ui/books")) {
            assertThat(fetch(url)).as(url).doesNotContain("<style", " style=");
        }
    }
}
