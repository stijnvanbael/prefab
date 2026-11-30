package com.example.members;

import be.appify.prefab.test.IntegrationTest;
import benchmark.support.Api;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class MemberRiskScoreAcceptanceTest {
    @Autowired
    MockMvc mockMvc;

    @Test
    void getByIdDoesNotReturnRiskScore() throws Exception {
        var api = new Api(mockMvc);
        var id = api.create("/members", """
                {"email": "ada@example.com"}
                """);

        api.get("/members/{id}", id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ada@example.com"))
                .andExpect(jsonPath("$.riskScore").doesNotExist());
    }

    @Test
    void listDoesNotReturnRiskScore() throws Exception {
        var api = new Api(mockMvc);
        api.create("/members", """
                {"email": "grace@example.com"}
                """);

        api.get("/members")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].email").exists())
                .andExpect(jsonPath("$.content[0].riskScore").doesNotExist());
    }

    @Test
    void reviewStillUsesTheStoredScore() throws Exception {
        var api = new Api(mockMvc);
        var trusted = api.create("/members", """
                {"email": "ada@example.com"}
                """);
        var unknown = api.create("/members", """
                {"email": "someone@elsewhere.org"}
                """);

        api.postEmpty("/members/{id}/review", trusted).andExpect(jsonPath("$.flagged").value(false));
        api.postEmpty("/members/{id}/review", unknown).andExpect(jsonPath("$.flagged").value(true));
    }

    @Test
    void clientsCannotSetTheScore() throws Exception {
        var api = new Api(mockMvc);
        var id = api.create("/members", """
                {"email": "someone@elsewhere.org", "riskScore": 0}
                """);

        api.postEmpty("/members/{id}/review", id).andExpect(jsonPath("$.flagged").value(true));
    }
}
