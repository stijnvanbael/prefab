package be.appify.prefab.rest;

import be.appify.prefab.core.problem.BadRequestException;
import be.appify.prefab.core.problem.NotFoundException;
import be.appify.prefab.core.security.RequestTarget;
import be.appify.prefab.core.security.RequestTargetResolver;
import be.appify.prefab.core.security.SecurityEventType;
import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import be.appify.prefab.rest.RecordedSecurityEvents.Rejection;
import java.security.Principal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        classes = SecurityEventHttpIntegrationTest.TestApplication.class,
        properties = {"prefab.rate-limit.enabled=true", "prefab.rate-limit.capacity=10",
                "prefab.rate-limit.refill-period=1h"})
@AutoConfigureMockMvc
class SecurityEventHttpIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private RecordedSecurityEvents events;

    @BeforeEach
    void forgetEarlierEvents() {
        events.clear();
    }

    @Test
    void recordsARequestThatAnswersNotFoundWithItsAggregateOperationAndClient() throws Exception {
        mockMvc.perform(get("/orders/missing").with(user("alice"))).andExpect(status().isNotFound());

        assertThat(events.rejections()).containsExactly(new Rejection(
                SecurityEventType.NOT_FOUND, new RequestTarget("Order", "getById"), "user:alice"));
    }

    @Test
    void recordsAnExceptionThatAnswersNotFoundTheSameWay() throws Exception {
        mockMvc.perform(get("/orders/hidden/owner").with(user("alice"))).andExpect(status().isNotFound());

        assertThat(events.rejections()).extracting(Rejection::type).containsExactly(SecurityEventType.NOT_FOUND);
    }

    @Test
    void recordsAValidationFailure() throws Exception {
        mockMvc.perform(get("/orders/invalid/input").with(user("alice"))).andExpect(status().isBadRequest());

        assertThat(events.rejections()).containsExactly(new Rejection(
                SecurityEventType.VALIDATION_FAILED, new RequestTarget("Order", "invalid"), "user:alice"));
    }

    @Test
    void recordsAnAccessDenial() throws Exception {
        mockMvc.perform(get("/orders/denied/access").with(user("alice"))).andExpect(status().isForbidden());

        assertThat(events.rejections()).extracting(Rejection::type).containsExactly(SecurityEventType.ACCESS_DENIED);
    }

    @Test
    void recordsAnAuthenticationFailureOfAnAnonymousClientByItsAddress() throws Exception {
        mockMvc.perform(get("/orders/unauthenticated/access").with(fromAddress("10.9.0.1")))
                .andExpect(status().isUnauthorized());

        assertThat(events.rejections()).containsExactly(new Rejection(
                SecurityEventType.AUTHENTICATION_FAILURE, new RequestTarget("Order", "unauthenticated"),
                "ip:10.9.0.1"));
    }

    @Test
    void recordsARateLimitRejection() throws Exception {
        var client = fromAddress("10.9.0.2");
        for (var request = 0; request < 10; request++) {
            mockMvc.perform(get("/orders/ok/fine").with(client)).andExpect(status().isOk());
        }
        events.clear();

        mockMvc.perform(get("/orders/ok/fine").with(client)).andExpect(status().isTooManyRequests());

        assertThat(events.rejections()).containsExactly(new Rejection(
                SecurityEventType.RATE_LIMITED, new RequestTarget("Order", "ok"), "ip:10.9.0.2"));
    }

    @Test
    void recordsNothingForARequestThatSucceeds() throws Exception {
        mockMvc.perform(get("/orders/ok/fine").with(fromAddress("10.9.0.3"))).andExpect(status().isOk());

        assertThat(events.rejections()).isEmpty();
    }

    @Test
    void recordsNothingForAPathWithoutEndpoint() throws Exception {
        mockMvc.perform(get("/no/such/path")).andExpect(status().isNotFound());

        assertThat(events.rejections()).isEmpty();
    }

    @Test
    void neverPutsTheRequestUriParametersOrBodyIntoTheEvent() throws Exception {
        mockMvc.perform(get("/orders/secret-id-123/owner").param("password", "hunter2")
                .header("Authorization", "Bearer top-secret-token").with(user("alice")))
                .andExpect(status().isNotFound());

        assertThat(events.rejections().toString())
                .doesNotContain("secret-id-123", "hunter2", "top-secret-token");
    }

    @Test
    void resolvesTheTargetOfARequestBeforeItIsDispatched(@Autowired RequestTargetResolver resolver) {
        var request = new org.springframework.mock.web.MockHttpServletRequest("GET", "/orders/anything");

        assertThat(resolver.resolve(request)).isEqualTo(new RequestTarget("Order", "getById"));
    }

    @Test
    void resolvesAPathWithoutEndpointAsUnknown(@Autowired RequestTargetResolver resolver) {
        var request = new org.springframework.mock.web.MockHttpServletRequest("GET", "/nothing/here");

        assertThat(resolver.resolve(request)).isEqualTo(RequestTarget.unknown());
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
    @Import({PrefabCoreConfiguration.class, PrefabRestAutoConfiguration.class, OrderController.class})
    static class TestApplication {

        @Bean
        RecordedSecurityEvents recordedSecurityEvents() {
            return new RecordedSecurityEvents();
        }
    }

    @RestController
    static class OrderController {
        @GetMapping("/orders/{id}")
        String getById(@PathVariable String id) {
            throw new NotFoundException("Order with id " + id);
        }

        @GetMapping("/orders/{id}/owner")
        String owner(@PathVariable String id) {
            throw new NotFoundException("Order with id " + id);
        }

        @GetMapping("/orders/invalid/input")
        String invalid() {
            throw new BadRequestException("The input is not valid");
        }

        @GetMapping("/orders/denied/access")
        @ResponseStatus(HttpStatus.FORBIDDEN)
        String denied() {
            return "";
        }

        @GetMapping("/orders/unauthenticated/access")
        @ResponseStatus(HttpStatus.UNAUTHORIZED)
        String unauthenticated() {
            return "";
        }

        @GetMapping("/orders/ok/fine")
        String ok() {
            return "fine";
        }
    }
}
