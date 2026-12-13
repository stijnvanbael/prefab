package be.appify.prefab.security;

import be.appify.prefab.core.security.RequestTarget;
import be.appify.prefab.core.security.RequestTargetResolver;
import be.appify.prefab.core.security.SecurityEventType;
import be.appify.prefab.core.security.SecurityEvents;
import be.appify.prefab.core.security.ToolCall;
import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import jakarta.servlet.Filter;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import static org.assertj.core.api.Assertions.assertThat;

/** The security filter chain records the requests it rejects and answers exactly as before. */
class SecurityEventRecordingTest {
    private static final String ADMIN_PATH = "/admin/orders";

    private final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(WebSecurityConfiguration.class))
            .withUserConfiguration(TestConfiguration.class)
            .withInitializer(context -> context.getBeanFactory().registerSingleton(
                    "prefabCoreConfiguration", new PrefabCoreConfiguration()));

    @Test
    void recordsARequestWithoutTokenAsAnAuthenticationFailureOfItsAddress() {
        contextRunner.run(context -> {
            var response = send(context, request("/orders/1", null));

            assertThat(response.getStatus()).isEqualTo(401);
            assertThat(response.getHeader("WWW-Authenticate")).startsWith("Bearer");
            assertThat(context.getBean(Recorder.class).rejections()).containsExactly(new Rejection(
                    SecurityEventType.AUTHENTICATION_FAILURE, new RequestTarget("Order", "getById"),
                    "ip:203.0.113.5"));
        });
    }

    @Test
    void recordsAnInvalidTokenAsAnAuthenticationFailureWithoutTheToken() {
        contextRunner.run(context -> {
            var response = send(context, request("/orders/1", "forged-token-value"));

            assertThat(response.getStatus()).isEqualTo(401);
            assertThat(response.getHeader("WWW-Authenticate")).contains("invalid_token");
            assertThat(context.getBean(Recorder.class).rejections())
                    .extracting(Rejection::type).containsExactly(SecurityEventType.AUTHENTICATION_FAILURE);
            assertThat(context.getBean(Recorder.class).rejections().toString())
                    .doesNotContain("forged-token-value");
        });
    }

    @Test
    void recordsADenialOfAnAuthenticatedPrincipalAsAccessDenied() {
        contextRunner.run(context -> {
            var response = send(context, request(ADMIN_PATH, "valid-token"));

            assertThat(response.getStatus()).isEqualTo(403);
            assertThat(context.getBean(Recorder.class).rejections()).containsExactly(new Rejection(
                    SecurityEventType.ACCESS_DENIED, new RequestTarget("Admin", "list"), "user:alice"));
        });
    }

    @Test
    void recordsNothingForARequestThatPasses() {
        contextRunner.run(context -> {
            var chain = new MockFilterChain();
            context.getBean("springSecurityFilterChain", Filter.class)
                    .doFilter(request("/orders/1", "valid-token"), new MockHttpServletResponse(), chain);

            assertThat(chain.getRequest()).isNotNull();
            assertThat(context.getBean(Recorder.class).rejections()).isEmpty();
        });
    }

    @Test
    void attributesARejectedRequestToUnknownWhenNoEndpointMatches() {
        contextRunner.run(context -> {
            send(context, request("/not/an/endpoint", null));

            assertThat(context.getBean(Recorder.class).rejections())
                    .extracting(Rejection::target).containsExactly(RequestTarget.unknown());
        });
    }

    @Test
    void answersWithoutEventsWhenTheApplicationHasNoRecorder() {
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(WebSecurityConfiguration.class))
                .withUserConfiguration(JwtConfiguration.class)
                .withInitializer(context -> context.getBeanFactory().registerSingleton(
                        "prefabCoreConfiguration", new PrefabCoreConfiguration()))
                .run(context -> assertThat(send(context, request("/orders/1", null)).getStatus()).isEqualTo(401));
    }

    private static MockHttpServletResponse send(ApplicationContext context, MockHttpServletRequest request)
            throws Exception {
        var response = new MockHttpServletResponse();
        context.getBean("springSecurityFilterChain", Filter.class).doFilter(request, response, new MockFilterChain());
        return response;
    }

    private static MockHttpServletRequest request(String path, String token) {
        var request = new MockHttpServletRequest("GET", path);
        request.setRemoteAddr("203.0.113.5");
        if (token != null) {
            request.addHeader("Authorization", "Bearer " + token);
        }
        return request;
    }

    record Rejection(SecurityEventType type, RequestTarget target, String client) {
    }

    static class Recorder implements SecurityEvents {
        private final List<Rejection> rejections = new CopyOnWriteArrayList<>();

        @Override
        public void rejected(SecurityEventType type, RequestTarget target, String client) {
            rejections.add(new Rejection(type, target, client));
        }

        @Override
        public void toolCall(ToolCall call) {
            // Not used by the filter chain
        }

        List<Rejection> rejections() {
            return List.copyOf(rejections);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class JwtConfiguration {

        @Bean
        JwtDecoder jwtDecoder() {
            return token -> {
                if (!"valid-token".equals(token)) {
                    throw new BadJwtException("Rejected");
                }
                return Jwt.withTokenValue(token).header("alg", "none").claim("sub", "alice").build();
            };
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class TestConfiguration extends JwtConfiguration {

        @Bean
        Recorder recorder() {
            return new Recorder();
        }

        @Bean
        HttpSecurityCustomizer adminOnly() {
            return http -> http.authorizeHttpRequests(auth -> auth.requestMatchers(ADMIN_PATH).hasRole("ADMIN"));
        }

        @Bean
        RequestTargetResolver requestTargetResolver() {
            return request -> switch (request.getRequestURI()) {
                case "/orders/1" -> new RequestTarget("Order", "getById");
                case ADMIN_PATH -> new RequestTarget("Admin", "list");
                default -> RequestTarget.unknown();
            };
        }
    }
}
