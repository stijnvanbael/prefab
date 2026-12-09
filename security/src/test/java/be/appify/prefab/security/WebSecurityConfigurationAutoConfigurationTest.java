package be.appify.prefab.security;

import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.OAuth2LoginAuthenticationFilter;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.DefaultSecurityFilterChain;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;

import static org.assertj.core.api.Assertions.assertThat;

class WebSecurityConfigurationAutoConfigurationTest {

    private final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(WebSecurityConfiguration.class))
            .withInitializer(context -> context.getBeanFactory().registerSingleton(
                    "prefabCoreConfiguration", new PrefabCoreConfiguration()));

    @Test
    void additionalPathScopedChainDoesNotRemovePrefabDefaultChain() {
        contextRunner.withUserConfiguration(AdditionalSecurityChainConfiguration.class).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBeansOfType(SecurityFilterChain.class))
                    .containsKeys("rootSecurityFilterChain", "publicEndpointSecurityFilterChain")
                    .doesNotContainKey("prefabSecurityFilterChain");

            var defaultChain = context.getBean("rootSecurityFilterChain", SecurityFilterChain.class);
            assertThat(defaultChain.matches(new MockHttpServletRequest("GET", "/private"))).isTrue();
            assertThat(context.getBean("prefabSecurityFilterChain", SecurityFilterChain.class)).isSameAs(defaultChain);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"rootSecurityFilterChain", "securityFilterChain", "prefabSecurityFilterChain"})
    void applicationReplacementSuppliesTheOnlyCatchAllChain(String beanName) {
        var replacement = new DefaultSecurityFilterChain(AnyRequestMatcher.INSTANCE);

        contextRunner.withBean(beanName, SecurityFilterChain.class, () -> replacement).run(context -> {
            assertThat(context).hasNotFailed();
            var chains = context.getBeansOfType(SecurityFilterChain.class);
            assertThat(chains).containsEntry(beanName, replacement);
            assertThat(chains.values())
                    .filteredOn(chain -> chain.matches(new MockHttpServletRequest("GET", "/api/products")))
                    .containsExactly(replacement);
        });
    }

    @Test
    void thymeleafUiUsesCsrfAndBrowserLoginWithoutChangingTheStatelessApiChain() {
        contextRunner.withUserConfiguration(AdditionalSecurityChainConfiguration.class).run(context -> {
            assertThat(context).hasNotFailed();
            var uiChain = context.getBean("prefabThymeleafSecurityFilterChain", SecurityFilterChain.class);
            var apiChain = context.getBean("rootSecurityFilterChain", SecurityFilterChain.class);

            assertThat(uiChain.matches(new MockHttpServletRequest("GET", "/ui/products"))).isTrue();
            assertThat(uiChain.matches(new MockHttpServletRequest("POST", "/login"))).isTrue();
            assertThat(uiChain.getFilters()).anyMatch(CsrfFilter.class::isInstance)
                    .anyMatch(UsernamePasswordAuthenticationFilter.class::isInstance)
                    .anyMatch(OAuth2LoginAuthenticationFilter.class::isInstance);
            assertThat(apiChain.matches(new MockHttpServletRequest("GET", "/api/products"))).isTrue();
        });
    }

    @Test
    void enablesBrowserLoginWithoutOAuthWhenThereAreNoClientRegistrations() {
        contextRunner.withUserConfiguration(JwtOnlyConfiguration.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    var uiChain = context.getBean("prefabThymeleafSecurityFilterChain", SecurityFilterChain.class);

                    assertThat(uiChain.getFilters()).anyMatch(CsrfFilter.class::isInstance)
                            .anyMatch(UsernamePasswordAuthenticationFilter.class::isInstance)
                            .noneMatch(OAuth2LoginAuthenticationFilter.class::isInstance);
                });
    }

    @Configuration(proxyBeanMethods = false)
    static class AdditionalSecurityChainConfiguration {

        @Bean
        JwtDecoder jwtDecoder() {
            return token -> Jwt.withTokenValue(token)
                    .header("alg", "none")
                    .claim("sub", "test")
                    .build();
        }

        @Bean
        ClientRegistrationRepository clientRegistrationRepository() {
            var registration = ClientRegistration.withRegistrationId("test")
                    .clientId("test-client")
                    .clientSecret("test-secret")
                    .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                    .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                    .authorizationUri("https://identity.example/authorize")
                    .tokenUri("https://identity.example/token")
                    .userInfoUri("https://identity.example/userinfo")
                    .userNameAttributeName("sub")
                    .clientName("test")
                    .build();
            return new InMemoryClientRegistrationRepository(registration);
        }

        @Bean
        @Order(1)
        SecurityFilterChain publicEndpointSecurityFilterChain(HttpSecurity http) throws Exception {
            return http.securityMatcher("/public/**")
                    .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                    .build();
        }

    }

    @Configuration(proxyBeanMethods = false)
    static class JwtOnlyConfiguration {

        @Bean
        JwtDecoder jwtDecoder() {
            return token -> Jwt.withTokenValue(token)
                    .header("alg", "none")
                    .claim("sub", "test")
                    .build();
        }
    }
}
