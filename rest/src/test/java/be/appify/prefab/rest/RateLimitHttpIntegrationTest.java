package be.appify.prefab.rest;

import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import java.security.Principal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        classes = RateLimitHttpIntegrationTest.TestApplication.class,
        properties = {"prefab.rate-limit.enabled=true", "prefab.rate-limit.capacity=2",
                "prefab.rate-limit.refill-period=1h"})
@AutoConfigureMockMvc
class RateLimitHttpIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void answersTooManyRequestsWithRetryAfterWhenAnAnonymousClientExceedsTheLimit() throws Exception {
        var client = fromAddress("10.1.0.1");

        mockMvc.perform(get("/ping").with(client)).andExpect(status().isOk());
        mockMvc.perform(get("/ping").with(client)).andExpect(status().isOk());
        var rejected = mockMvc.perform(get("/ping").with(client))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn().getResponse();

        assertThat(Long.parseLong(rejected.getHeader(HttpHeaders.RETRY_AFTER))).isBetween(1L, 1800L);
        assertThat(rejected.getContentAsString()).startsWith("{\"code\":\"TOO_MANY_REQUESTS\"");
    }

    @Test
    void limitsEveryAnonymousAddressSeparately() throws Exception {
        for (var request = 0; request < 3; request++) {
            mockMvc.perform(get("/ping").with(fromAddress("10.2.0.1")));
        }

        mockMvc.perform(get("/ping").with(fromAddress("10.2.0.2"))).andExpect(status().isOk());
    }

    @Test
    void limitsAnAuthenticatedPrincipalAcrossAddresses() throws Exception {
        mockMvc.perform(get("/ping").with(user("ann")).with(fromAddress("10.3.0.1"))).andExpect(status().isOk());
        mockMvc.perform(get("/ping").with(user("ann")).with(fromAddress("10.3.0.2"))).andExpect(status().isOk());

        mockMvc.perform(get("/ping").with(user("ann")).with(fromAddress("10.3.0.3")))
                .andExpect(status().isTooManyRequests());
        mockMvc.perform(get("/ping").with(user("bob")).with(fromAddress("10.3.0.3"))).andExpect(status().isOk());
    }

    @Test
    void doesNotCountRequestsThatHaveNoApplicationEndpoint() throws Exception {
        var client = fromAddress("10.4.0.1");

        for (var request = 0; request < 5; request++) {
            mockMvc.perform(get("/missing").with(client)).andExpect(status().isNotFound());
        }

        mockMvc.perform(get("/ping").with(client)).andExpect(status().isOk());
    }

    private static RequestPostProcessor fromAddress(String address) {
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }

    private static RequestPostProcessor user(String name) {
        Principal principal = () -> name;
        return request -> {
            request.setUserPrincipal(principal);
            return request;
        };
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
