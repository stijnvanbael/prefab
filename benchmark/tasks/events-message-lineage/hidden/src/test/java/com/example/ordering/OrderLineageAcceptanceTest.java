package com.example.ordering;

import be.appify.prefab.core.domain.MessageLineageHeaders;
import be.appify.prefab.test.IntegrationTest;
import be.appify.prefab.test.inmemory.messaging.EncodedMessage;
import be.appify.prefab.test.inmemory.messaging.InMemoryEventBus;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@TestPropertySource(properties = "prefab.test.containers=false")
class OrderLineageAcceptanceTest {
    @Autowired MockMvc mvc;
    @Autowired InMemoryEventBus bus;

    @Test
    void eventIdentifiesTheRequestThatCausedIt() throws Exception {
        var messages = new ArrayList<EncodedMessage>();
        try (var ignored = bus.subscribe("orders", "acceptance", messages::add)) {
            mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON)
                            .header(MessageLineageHeaders.MESSAGE_ID, "request-123")
                            .content("{\"customer\":\"Ada\"}"))
                    .andExpect(status().isCreated());

            assertThat(messages).singleElement().satisfies(message -> {
                assertThat(message.headers()).containsEntry(MessageLineageHeaders.CORRELATION_IDS, "request-123");
                assertThat(message.headers().get(MessageLineageHeaders.MESSAGE_ID)).isNotBlank()
                        .isNotEqualTo("request-123");
            });
        }
    }
}
