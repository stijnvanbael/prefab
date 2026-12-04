package com.example.support;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.test.IntegrationTest;
import benchmark.support.Api;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class TicketFrontendAcceptanceTest {
    @Autowired
    MockMvc mockMvc;
    @Autowired
    ApplicationContext context;

    @Test
    void ticketDeclaresTheRestFrontend() {
        assertThat(Ticket.class.getAnnotation(Aggregate.class).frontends()).containsExactly("rest");
    }

    @Test
    void existingEndpointsKeepWorking() throws Exception {
        var api = new Api(mockMvc);
        var id = api.create("/tickets", """
                {"title": "Printer on fire"}
                """);

        api.get("/tickets/{id}", id).andExpect(status().isOk()).andExpect(jsonPath("$.priority").value("NORMAL"));
        api.delete("/tickets/{id}", id).andExpect(status().is2xxSuccessful());
        api.get("/tickets/{id}", id).andExpect(status().isNotFound());
    }

    @Test
    void escalateIsNotReachableOverHttp() throws Exception {
        var api = new Api(mockMvc);
        var id = api.create("/tickets", """
                {"title": "Printer on fire"}
                """);

        var status = api.put("/tickets/{id}/escalate", "{}", id).andReturn().getResponse().getStatus();
        assertThat(status).isIn(404, 405);
        api.get("/tickets/{id}", id).andExpect(jsonPath("$.priority").value("NORMAL"));
    }

    @Test
    void escalateIsAvailableThroughTheGeneratedService() throws Exception {
        var api = new Api(mockMvc);
        var id = api.create("/tickets", """
                {"title": "Printer on fire"}
                """);
        var serviceType = Class.forName("com.example.support.application.TicketService");

        var result = serviceType.getMethod("escalate", String.class).invoke(context.getBean(serviceType), id);

        assertThat(((Optional<?>) result)).isPresent();
        api.get("/tickets/{id}", id).andExpect(jsonPath("$.priority").value("URGENT"));
    }

    @Test
    void pairedCreateRequiresItsUpdateToSelectRest() throws Exception {
        var serviceType = Class.forName("com.example.support.application.TicketImportService");
        assertThat(serviceType.getDeclaredMethods()).anyMatch(method -> method.getName().equals("create"));

        new Api(mockMvc).put("/ticket-imports/{id}", "{}", "import-1")
                .andExpect(status().isNotFound());
    }
}
