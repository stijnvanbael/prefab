package com.example.expenses;

import be.appify.prefab.test.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Only managers approve expenses; employees may not, and anonymous callers are not even identified. */
@IntegrationTest
class ExpenseApprovalSecurityTest {

    @Autowired
    MockMvc mockMvc;

    private String submittedExpense() throws Exception {
        var location = mockMvc.perform(post("/expenses")
                        .with(user("employee").roles("EMPLOYEE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\": \"Train ticket\", \"amount\": 42.50}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
        return location.substring(location.lastIndexOf('/') + 1);
    }

    @Test
    void managersApprove() throws Exception {
        var id = submittedExpense();

        mockMvc.perform(post("/expenses/{id}/approve", id).with(user("manager").roles("MANAGER")))
                .andExpect(status().isOk());
    }

    @Test
    void employeesDoNotApprove() throws Exception {
        var id = submittedExpense();

        mockMvc.perform(post("/expenses/{id}/approve", id).with(user("employee").roles("EMPLOYEE")))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonymousCallersAreNotIdentified() throws Exception {
        var id = submittedExpense();

        mockMvc.perform(post("/expenses/{id}/approve", id)).andExpect(status().isUnauthorized());
    }
}
