package com.example.blog;

import be.appify.prefab.test.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class CrossOriginAcceptanceTest {
    private static final String ALLOWED = "https://blog.example.org";
    private static final String OTHER = "https://evil.example.com";

    @Autowired
    MockMvc mockMvc;

    @Test
    void theBlogOriginPassesThePreflightOfACreate() throws Exception {
        mockMvc.perform(options("/articles")
                        .header("Origin", ALLOWED)
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "Authorization,Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", ALLOWED));
    }

    @Test
    void theBlogOriginPassesThePreflightOfARead() throws Exception {
        mockMvc.perform(options("/articles")
                        .header("Origin", ALLOWED)
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "Authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", ALLOWED));
    }

    @Test
    void otherOriginsAreRejected() throws Exception {
        mockMvc.perform(options("/articles")
                        .header("Origin", OTHER)
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/articles").header("Origin", OTHER)).andExpect(status().isForbidden());
    }

    @Test
    void methodsTheApplicationDoesNotNeedAreRejected() throws Exception {
        mockMvc.perform(options("/articles/1")
                        .header("Origin", ALLOWED)
                        .header("Access-Control-Request-Method", "DELETE"))
                .andExpect(status().isForbidden());
    }

    @Test
    void theEndpointStillRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/articles").header("Origin", ALLOWED)).andExpect(status().isUnauthorized());
    }
}
