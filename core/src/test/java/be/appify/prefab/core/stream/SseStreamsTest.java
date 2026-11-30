package be.appify.prefab.core.stream;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;

class SseStreamsTest {

    private final StreamPublisher publisher = new StreamPublisher() {
    };
    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new TestController(publisher)).build();

    @Test
    void streamsPublishedMessagesAsServerSentEvents() throws Exception {
        var result = mockMvc.perform(get("/stream")).andExpect(request().asyncStarted()).andReturn();

        publisher.publish("1", new StreamMessage("token", "hello", false));
        publisher.publish("1", new StreamMessage("token", "bye", true));

        assertThat(result.getResponse().getContentAsString())
                .contains("event:token")
                .contains("data: hello")
                .contains("data: bye");
    }

    @Test
    void terminalMessageEndsTheSubscription() throws Exception {
        mockMvc.perform(get("/stream")).andExpect(request().asyncStarted());

        publisher.publish("1", new StreamMessage("token", "last", true));

        // The subscription is gone: publishing again reaches nobody and does not fail
        publisher.publish("1", new StreamMessage("token", "late", false));
    }

    @RestController
    static class TestController {
        private final StreamPublisher publisher;

        TestController(StreamPublisher publisher) {
            this.publisher = publisher;
        }

        @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
        SseEmitter stream() {
            return SseStreams.subscribe(publisher, "1");
        }
    }
}
