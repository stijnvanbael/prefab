package com.example.blog;

import be.appify.prefab.test.IntegrationTest;
import benchmark.support.Api;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class SinglePublicArticleAcceptanceTest {
    @Autowired
    MockMvc mockMvc;

    @Test
    void anonymousReadersSeeOneArticle() throws Exception {
        var id = new Api(mockMvc).with(user("editor")).create("/articles", "{\"title\": \"Hello\", \"body\": \"World\"}");

        new Api(mockMvc).get("/articles/{id}", id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Hello"));
    }

    @Test
    void listingAndWritingStillRequireAuthentication() throws Exception {
        var anonymous = new Api(mockMvc);

        anonymous.get("/articles").andExpect(status().isUnauthorized());
        anonymous.post("/articles", "{\"title\": \"Spam\", \"body\": \"Spam\"}").andExpect(status().isUnauthorized());
    }

    @Test
    void securityReportListsOnlyTheSingleArticleReadAsPublic() throws IOException {
        var report = Files.readString(Path.of("target", "prefab", "security-report.md"));

        var anonymousRows = report.lines()
                .filter(line -> line.startsWith("| Article") && line.contains("ANONYMOUS"))
                .toList();
        assertThat(anonymousRows).hasSize(1);
        assertThat(anonymousRows.getFirst()).contains("`/articles/{id}`", "ANONYMOUS (declared public)");
    }
}
