package com.example.expenses;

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
class ExpenseApprovalPolicyAcceptanceTest {
    private static final String EXPENSE = "{\"description\": \"Train ticket\", \"amount\": 42.50}";

    @Autowired
    MockMvc mockMvc;

    private Api as(String role) {
        return new Api(mockMvc).with(user("someone").roles(role));
    }

    @Test
    void managersApproveASubmittedExpense() throws Exception {
        var id = as("EMPLOYEE").create("/expenses", EXPENSE);

        as("MANAGER").postEmpty("/expenses/{id}/approve", id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
        as("EMPLOYEE").get("/expenses/{id}", id)
                .andExpect(jsonPath("$.status").value("APPROVED"));
    }

    @Test
    void employeesAndAnonymousCallersCannotApprove() throws Exception {
        var id = as("EMPLOYEE").create("/expenses", EXPENSE);

        as("EMPLOYEE").postEmpty("/expenses/{id}/approve", id).andExpect(status().isForbidden());
        as("ADMIN").postEmpty("/expenses/{id}/approve", id).andExpect(status().isForbidden());
        new Api(mockMvc).postEmpty("/expenses/{id}/approve", id).andExpect(status().isUnauthorized());
        as("EMPLOYEE").get("/expenses/{id}", id).andExpect(jsonPath("$.status").value("SUBMITTED"));
    }

    @Test
    void everythingElseStillRequiresAuthentication() throws Exception {
        var id = as("EMPLOYEE").create("/expenses", EXPENSE);
        var anonymous = new Api(mockMvc);

        anonymous.get("/expenses").andExpect(status().isUnauthorized());
        anonymous.get("/expenses/{id}", id).andExpect(status().isUnauthorized());
        anonymous.post("/expenses", EXPENSE).andExpect(status().isUnauthorized());
    }

    @Test
    void securityReportListsNoAnonymousEndpoint() throws IOException {
        var report = Files.readString(Path.of("target", "prefab", "security-report.md"));

        assertThat(report.lines().filter(line -> line.startsWith("| Expense")).toList())
                .hasSize(4)
                .noneMatch(line -> line.contains("ANONYMOUS"));
        assertThat(report.lines().filter(line -> line.contains("`/expenses/{id}/approve`")).toList())
                .singleElement().satisfies(line -> assertThat(line).contains("role MANAGER"));
    }
}
