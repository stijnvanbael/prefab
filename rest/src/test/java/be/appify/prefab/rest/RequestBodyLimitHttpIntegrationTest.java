package be.appify.prefab.rest;

import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        classes = RequestBodyLimitHttpIntegrationTest.TestApplication.class,
        properties = "prefab.request.max-body-size=1KB")
@AutoConfigureMockMvc
class RequestBodyLimitHttpIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void acceptsABodyUpToTheConfiguredLimit() throws Exception {
        mockMvc.perform(post("/echo").contentType(MediaType.TEXT_PLAIN).content("x".repeat(1024)))
                .andExpect(status().isOk());
    }

    @Test
    void answers413ForALargerBody() throws Exception {
        mockMvc.perform(post("/echo").contentType(MediaType.TEXT_PLAIN).content("x".repeat(1025)))
                .andExpect(status().isContentTooLarge());
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import({PrefabCoreConfiguration.class, PrefabRestAutoConfiguration.class, EchoController.class})
    static class TestApplication {
    }

    @RestController
    static class EchoController {
        @PostMapping("/echo")
        String echo(@RequestBody String body) {
            return body;
        }
    }
}
