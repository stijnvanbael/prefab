package be.appify.prefab.rest;

import be.appify.prefab.core.ratelimit.RateLimiter;
import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = RateLimitDisabledIntegrationTest.TestApplication.class)
@AutoConfigureMockMvc
class RateLimitDisabledIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ApplicationContext context;

    @Test
    void limitsNothingUnlessRateLimitingIsEnabled() throws Exception {
        for (var request = 0; request < 300; request++) {
            mockMvc.perform(get("/ping")).andExpect(status().isOk());
        }

        assertThat(context.getBeanNamesForType(RateLimiter.class)).isEmpty();
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import({PrefabCoreConfiguration.class, PrefabRestAutoConfiguration.class, PingController.class})
    static class TestApplication {
    }

    @RestController
    static class PingController {
        @GetMapping("/ping")
        String ping() {
            return "pong";
        }
    }
}
