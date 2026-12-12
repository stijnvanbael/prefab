package com.example.loyalty;

import be.appify.prefab.test.IntegrationTest;
import benchmark.support.Api;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class OversizedEventAcceptanceTest {
    @Autowired
    MockMvc mockMvc;

    @Test
    void anOversizedEventIsRefusedWhileItsNeighboursAreHandled() throws Exception {
        var api = new Api(mockMvc);
        var before = api.create("/customers", "{\"name\": \"Before\", \"note\": \"short\"}");
        var oversized = api.create("/customers",
                "{\"name\": \"Oversized\", \"note\": \"%s\"}".formatted("x".repeat(5_000)));
        var after = api.create("/customers", "{\"name\": \"After\", \"note\": \"short\"}");

        // The events of one topic are handled in order, so once the later customers have an account the oversized
        // event has been handled, or refused.
        Api.eventually(Duration.ofSeconds(20), () -> {
            assertThat(accountsOf(api, before)).hasSize(1);
            assertThat(accountsOf(api, after)).hasSize(1);
        });
        assertThat(accountsOf(api, oversized)).isEmpty();
    }

    @Test
    void anEventJustBelowTheLimitIsStillHandled() throws Exception {
        var api = new Api(mockMvc);
        var customer = api.create("/customers", "{\"name\": \"Large\", \"note\": \"%s\"}".formatted("x".repeat(1_000)));

        Api.eventually(Duration.ofSeconds(20), () -> assertThat(accountsOf(api, customer)).hasSize(1));
    }

    private static List<Object> accountsOf(Api api, String customer) throws Exception {
        var page = api.get("/loyalty-accounts?customer={customer}", customer).andExpect(status().isOk());
        return Api.read(page, "$.content[*].id");
    }
}
