package be.appify.prefab.security;

import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import jakarta.servlet.Filter;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

/** What an anonymous caller can read from the default API chain: the health endpoint, and the API map only when asked. */
class ReconnaissanceSurfaceTest {

    private static final String[] DOCUMENTATION = {
            "/v3/api-docs", "/v3/api-docs/swagger-config", "/swagger-ui/index.html", "/swagger-ui.html",
            "/async-api", "/async-api/asyncapi.json"};

    private final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(WebSecurityConfiguration.class))
            .withUserConfiguration(JwtConfiguration.class)
            .withInitializer(context -> context.getBeanFactory().registerSingleton(
                    "prefabCoreConfiguration", new PrefabCoreConfiguration()));

    @ParameterizedTest
    @ValueSource(strings = {"/v3/api-docs", "/v3/api-docs/swagger-config", "/swagger-ui/index.html",
            "/swagger-ui.html", "/async-api", "/async-api/asyncapi.json"})
    void documentationRequiresAuthenticationByDefault(String path) {
        contextRunner.run(context -> assertThat(reaches(context, path)).isFalse());
    }

    @Test
    void documentationIsAnonymousWhenDeclaredPublic() {
        contextRunner.withPropertyValues("prefab.security.public-docs=true").run(context -> {
            for (var path : DOCUMENTATION) {
                assertThat(reaches(context, path)).as(path).isTrue();
            }
        });
    }

    @Test
    void publicDocumentationDoesNotOpenActuatorOrTheApi() {
        contextRunner.withPropertyValues("prefab.security.public-docs=true").run(context -> {
            assertThat(reaches(context, "/actuator/info")).isFalse();
            assertThat(reaches(context, "/products")).isFalse();
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator", "/actuator/info", "/actuator/env", "/actuator/beans", "/actuator/metrics",
            "/actuator/prometheus", "/actuator/mappings"})
    void actuatorEndpointsOtherThanHealthRequireAuthentication(String path) {
        contextRunner.run(context -> assertThat(reaches(context, path)).isFalse());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness"})
    void healthIsAnonymous(String path) {
        contextRunner.run(context -> assertThat(reaches(context, path)).isTrue());
    }

    /** Whether an anonymous GET passes the security chain, so that a controller would see it. */
    private static boolean reaches(ApplicationContext context, String path) throws Exception {
        var chain = context.getBean("springSecurityFilterChain", Filter.class);
        var filterChain = new MockFilterChain();
        var response = new MockHttpServletResponse();
        chain.doFilter(new MockHttpServletRequest("GET", path), response, filterChain);
        if (filterChain.getRequest() == null) {
            assertThat(response.getStatus()).as(path).isEqualTo(401);
            return false;
        }
        return true;
    }

    @Configuration(proxyBeanMethods = false)
    static class JwtConfiguration {

        @Bean
        JwtDecoder jwtDecoder() {
            return token -> Jwt.withTokenValue(token).header("alg", "none").claim("sub", "test").build();
        }
    }
}
