package be.appify.prefab.security;

import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import jakarta.servlet.Filter;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The baseline response headers and the cross-origin policy of the REST chain and of the Thymeleaf chain. */
class BrowserHardeningTest {

    private static final String API = "/products";
    private static final String UI = "/ui/products";
    private static final String ORIGIN = "https://app.example.com";

    private final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(WebSecurityConfiguration.class))
            .withUserConfiguration(JwtConfiguration.class)
            .withInitializer(context -> context.getBeanFactory().registerSingleton(
                    "prefabCoreConfiguration", new PrefabCoreConfiguration()));

    @ParameterizedTest
    @ValueSource(strings = {API, UI})
    void bothChainsSendTheBaselineHeaders(String path) {
        contextRunner.run(context -> {
            var response = send(context, secureGet(path));

            assertThat(response.getHeader("Content-Security-Policy"))
                    .isEqualTo("default-src 'self'; frame-ancestors 'none'");
            assertThat(response.getHeader("Referrer-Policy")).isEqualTo("strict-origin-when-cross-origin");
            assertThat(response.getHeader("Permissions-Policy"))
                    .contains("camera=()", "microphone=()", "geolocation=()", "payment=()");
            assertThat(response.getHeader("Strict-Transport-Security"))
                    .isEqualTo("max-age=31536000 ; includeSubDomains");
            assertThat(response.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {API, UI})
    void hstsIsNotSentOverPlainHttp(String path) {
        contextRunner.run(context ->
                assertThat(send(context, new MockHttpServletRequest("GET", path)).getHeader("Strict-Transport-Security"))
                        .isNull());
    }

    @ParameterizedTest
    @ValueSource(strings = {API, UI})
    void crossOriginRequestsAreRejectedByDefault(String path) {
        contextRunner.run(context -> {
            var response = send(context, crossOrigin("GET", path, ORIGIN));

            assertThat(response.getStatus()).isEqualTo(403);
            assertThat(response.getHeader("Access-Control-Allow-Origin")).isNull();
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {API, UI})
    void preflightRequestsAreRejectedByDefault(String path) {
        contextRunner.run(context -> {
            var response = send(context, preflight(path, ORIGIN, "POST"));

            assertThat(response.getStatus()).isEqualTo(403);
            assertThat(response.getHeader("Access-Control-Allow-Origin")).isNull();
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {API, UI})
    void sameOriginRequestsAreNotTreatedAsCrossOrigin(String path) {
        contextRunner.run(context -> {
            var request = new MockHttpServletRequest("GET", path);
            request.addHeader("Origin", "http://localhost");

            assertThat(send(context, request).getStatus()).isNotEqualTo(403);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {API, UI})
    void configuredOriginsPassThePreflight(String path) {
        contextRunner.withPropertyValues(
                "prefab.security.cors.allowed-origins=" + ORIGIN,
                "prefab.security.cors.allowed-methods=GET,POST",
                "prefab.security.cors.allowed-headers=Authorization,Content-Type",
                "prefab.security.cors.max-age=10m").run(context -> {
            var request = preflight(path, ORIGIN, "POST");
            request.addHeader("Access-Control-Request-Headers", "Authorization");

            var response = send(context, request);

            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(response.getHeader("Access-Control-Allow-Origin")).isEqualTo(ORIGIN);
            assertThat(response.getHeader("Access-Control-Allow-Methods")).isEqualTo("GET,POST");
            assertThat(response.getHeader("Access-Control-Max-Age")).isEqualTo("600");
        });
    }

    @Test
    void configuredOriginsAreTheOnlyOnesAllowed() {
        contextRunner.withPropertyValues("prefab.security.cors.allowed-origins=" + ORIGIN).run(context -> {
            assertThat(send(context, preflight(API, ORIGIN, "GET")).getStatus()).isEqualTo(200);
            assertThat(send(context, preflight(API, "https://evil.example.org", "GET")).getStatus()).isEqualTo(403);
        });
    }

    @Test
    void methodsOutsideTheConfiguredListAreRejected() {
        contextRunner.withPropertyValues(
                "prefab.security.cors.allowed-origins=" + ORIGIN,
                "prefab.security.cors.allowed-methods=GET").run(context ->
                assertThat(send(context, preflight(API, ORIGIN, "DELETE")).getStatus()).isEqualTo(403));
    }

    @Test
    void credentialsAreOnlyAllowedWhenConfigured() {
        contextRunner.withPropertyValues(
                "prefab.security.cors.allowed-origins=" + ORIGIN,
                "prefab.security.cors.allow-credentials=true").run(context ->
                assertThat(send(context, preflight(API, ORIGIN, "GET")).getHeader("Access-Control-Allow-Credentials"))
                        .isEqualTo("true"));
        contextRunner.withPropertyValues("prefab.security.cors.allowed-origins=" + ORIGIN).run(context ->
                assertThat(send(context, preflight(API, ORIGIN, "GET")).getHeader("Access-Control-Allow-Credentials"))
                        .isNull());
    }

    @Test
    void wildcardOriginWithCredentialsFailsTheStartup() {
        contextRunner.withPropertyValues(
                "prefab.security.cors.allowed-origins=*",
                "prefab.security.cors.allow-credentials=true").run(context ->
                assertThat(context).hasFailed().getFailure()
                        .hasStackTraceContaining("prefab.security.cors.allow-credentials=true"));
    }

    @Test
    void anApplicationCorsSourceReplacesThePropertyPolicy() {
        contextRunner.withUserConfiguration(OwnCorsConfiguration.class).run(context -> {
            assertThat(send(context, preflight(API, "https://own.example.com", "GET")).getStatus()).isEqualTo(200);
            assertThat(send(context, preflight(API, ORIGIN, "GET")).getStatus()).isEqualTo(403);
        });
    }

    @Test
    void aCustomizerThatConfiguresCorsKeepsControl() {
        contextRunner.withUserConfiguration(CorsCustomizerConfiguration.class)
                .withPropertyValues("prefab.security.cors.allowed-origins=" + ORIGIN).run(context -> {
            assertThat(send(context, preflight(API, "https://customizer.example.com", "GET")).getStatus())
                    .isEqualTo(200);
            assertThat(send(context, preflight(API, ORIGIN, "GET")).getStatus()).isEqualTo(403);
        });
    }

    @Test
    void settingsParserReturnsDefaultsForMethodsAndHeaders() {
        var environment = new org.springframework.mock.env.MockEnvironment()
                .withProperty("prefab.security.cors.allowed-origins", ORIGIN);

        var source = new CrossOriginSettings(environment).source();

        var configuration = source.getCorsConfiguration(new MockHttpServletRequest("GET", API));
        assertThat(configuration).isNotNull();
        assertThat(configuration.getAllowedMethods()).containsExactly("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE");
        assertThat(configuration.getAllowedHeaders()).containsExactly("Authorization", "Content-Type", "Accept");
        assertThat(configuration.getAllowCredentials()).isFalse();
    }

    @Test
    void settingsRejectWildcardWithCredentials() {
        var environment = new org.springframework.mock.env.MockEnvironment()
                .withProperty("prefab.security.cors.allowed-origins", "*")
                .withProperty("prefab.security.cors.allow-credentials", "true");

        assertThatThrownBy(() -> new CrossOriginSettings(environment).source())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("allow-credentials");
    }

    private static MockHttpServletRequest secureGet(String path) {
        var request = new MockHttpServletRequest("GET", path);
        request.setSecure(true);
        request.setScheme("https");
        request.setServerPort(443);
        return request;
    }

    private static MockHttpServletRequest crossOrigin(String method, String path, String origin) {
        var request = new MockHttpServletRequest(method, path);
        request.addHeader("Origin", origin);
        return request;
    }

    private static MockHttpServletRequest preflight(String path, String origin, String method) {
        var request = crossOrigin("OPTIONS", path, origin);
        request.addHeader("Access-Control-Request-Method", method);
        return request;
    }

    private static MockHttpServletResponse send(ApplicationContext context, MockHttpServletRequest request)
            throws Exception {
        var response = new MockHttpServletResponse();
        context.getBean("springSecurityFilterChain", Filter.class).doFilter(request, response, new MockFilterChain());
        return response;
    }

    @Configuration(proxyBeanMethods = false)
    static class JwtConfiguration {

        @Bean
        JwtDecoder jwtDecoder() {
            return token -> Jwt.withTokenValue(token).header("alg", "none").claim("sub", "test").build();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class CorsCustomizerConfiguration {

        @Bean
        HttpSecurityCustomizer corsFromTheApplication() {
            var configuration = new CorsConfiguration();
            configuration.setAllowedOrigins(List.of("https://customizer.example.com"));
            configuration.setAllowedMethods(List.of("GET"));
            var source = new UrlBasedCorsConfigurationSource();
            source.registerCorsConfiguration("/**", configuration);
            return http -> http.cors(cors -> cors.configurationSource(source));
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class OwnCorsConfiguration {

        @Bean
        CorsConfigurationSource corsConfigurationSource() {
            var configuration = new CorsConfiguration();
            configuration.setAllowedOrigins(List.of("https://own.example.com"));
            configuration.setAllowedMethods(List.of("GET"));
            var source = new UrlBasedCorsConfigurationSource();
            source.registerCorsConfiguration("/**", configuration);
            return source;
        }
    }
}
