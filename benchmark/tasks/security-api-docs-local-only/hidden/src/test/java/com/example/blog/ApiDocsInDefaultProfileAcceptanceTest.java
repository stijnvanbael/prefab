package com.example.blog;

import be.appify.prefab.test.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class ApiDocsInDefaultProfileAcceptanceTest {
    @Autowired
    MockMvc mockMvc;

    @Test
    void documentationRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isUnauthorized());
    }

    @Test
    void authenticatedUsersStillReadTheDocumentation() throws Exception {
        mockMvc.perform(get("/v3/api-docs").with(user("developer"))).andExpect(status().isOk());
    }

    @Test
    void blogAndActuatorStayProtected() throws Exception {
        mockMvc.perform(get("/articles")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/info")).andExpect(status().isUnauthorized());
    }
}
