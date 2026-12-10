package be.appify.prefab.example.showcase;

import be.appify.prefab.test.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Covers the generated AsyncAPI document. It describes the channels of the messaging platform, so unlike the security
 * and OpenAPI tests it runs on every variant.
 */
@IntegrationTest
class ShowcaseAsyncApiIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    void asyncApiDocumentIsServed() throws Exception {
        mockMvc.perform(get("/async-api/asyncapi.json").with(user("reader")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.asyncapi").exists())
                .andExpect(jsonPath("$.channels['showcase.order']").exists());
    }
}
