package be.appify.prefab.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

class AnonymousAccessTest {

    @Test
    void onlyTheHealthEndpointIsAnonymousByDefault() {
        var access = new AnonymousAccess(new MockEnvironment());

        assertThat(access.paths()).containsExactly("/actuator/health", "/actuator/health/**");
    }

    @Test
    void healthFollowsTheActuatorBasePath() {
        var environment = new MockEnvironment().withProperty("management.endpoints.web.base-path", "manage/");

        assertThat(new AnonymousAccess(environment).paths()).containsExactly("/manage/health", "/manage/health/**");
    }

    @Test
    void documentationIsAnonymousWhenDeclaredPublic() {
        var environment = new MockEnvironment().withProperty(AnonymousAccess.PUBLIC_DOCS, "true");

        assertThat(new AnonymousAccess(environment).paths()).contains(
                "/actuator/health", "/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**",
                "/async-api", "/async-api/**");
    }

    @Test
    void documentationFollowsTheSpringDocPaths() {
        var environment = new MockEnvironment()
                .withProperty(AnonymousAccess.PUBLIC_DOCS, "true")
                .withProperty("springdoc.api-docs.path", "/docs/openapi")
                .withProperty("springdoc.swagger-ui.path", "/docs/ui");

        assertThat(new AnonymousAccess(environment).paths())
                .contains("/docs/openapi", "/docs/openapi/**", "/docs/ui")
                .doesNotContain("/v3/api-docs");
    }
}
