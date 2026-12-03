package com.example.billing;

import be.appify.prefab.test.IntegrationTest;
import benchmark.support.Api;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class InvoicePrecisionAcceptanceTest {
    @Autowired
    MockMvc mockMvc;

    @Test
    void exactAmountAndLargeSerialAreStoredUnchanged() throws Exception {
        var api = new Api(mockMvc);
        var id = api.create("/invoices", """
                {"amount": 99999999.99, "serial": 12345678901234567890}
                """);
        api.get("/invoices/{id}", id)
                .andExpect(jsonPath("$.amount").value(99999999.99))
                .andExpect(content().string(containsString("12345678901234567890")));
    }

    @Test
    void amountWithOneDecimalIsAccepted() throws Exception {
        new Api(mockMvc).post("/invoices", "{\"amount\": 1234.5, \"serial\": 1}")
                .andExpect(status().isCreated());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"amount\": 10.005, \"serial\": 1}",
            "{\"amount\": 12345678901.00, \"serial\": 1}",
            "{\"amount\": 1.00, \"serial\": 123456789012345678901}"
    })
    void valueBeyondTheDeclaredPrecisionIsRejected(String body) throws Exception {
        new Api(mockMvc).post("/invoices", body).andExpect(status().isBadRequest());
    }
}
