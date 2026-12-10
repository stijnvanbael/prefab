package be.appify.prefab.security;

import be.appify.prefab.core.diagnostics.PrefabConfigurationException;
import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class JwtAudienceCheckTest {
    private static final String WARNING = "accepts access tokens that the identity provider issued for another application";
    private static final String JWK_SET_URI = "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=https://login.example/jwks";

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    WebSecurityConfiguration.class, OAuth2ResourceServerAutoConfiguration.class))
            .withInitializer(context -> context.getBeanFactory().registerSingleton(
                    "prefabCoreConfiguration", new PrefabCoreConfiguration()))
            .withPropertyValues(JWK_SET_URI);

    @Test
    void warnsOnceNamingTheAudiencesProperty(CapturedOutput output) {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(output.getAll().split(WARNING, -1)).hasSize(2);
            assertThat(output.getAll())
                    .contains("spring.security.oauth2.resourceserver.jwt.audiences")
                    .contains("prefab.security.require-audience=true");
        });
    }

    @Test
    void failsTheStartupInStrictMode() {
        runner.withPropertyValues("prefab.security.require-audience=true")
                .run(context -> assertThat(context).getFailure()
                        .hasRootCauseInstanceOf(PrefabConfigurationException.class)
                        .hasMessageContaining("spring.security.oauth2.resourceserver.jwt.audiences"));
    }

    @Test
    void isSilentWhenAnAudienceIsConfigured(CapturedOutput output) {
        runner.withPropertyValues("prefab.security.require-audience=true",
                        "spring.security.oauth2.resourceserver.jwt.audiences=orders-api")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(output.getAll()).doesNotContain(WARNING);
                });
    }

    @Test
    void acceptsAnIndexedAudienceList(CapturedOutput output) {
        runner.withPropertyValues("prefab.security.require-audience=true",
                        "spring.security.oauth2.resourceserver.jwt.audiences[0]=orders-api")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(output.getAll()).doesNotContain(WARNING);
                });
    }

    @Test
    void treatsABlankAudienceAsMissing() {
        runner.withPropertyValues("prefab.security.require-audience=true",
                        "spring.security.oauth2.resourceserver.jwt.audiences= ")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void leavesAnApplicationDefinedDecoderAlone(CapturedOutput output) {
        runner.withPropertyValues("prefab.security.require-audience=true")
                .withUserConfiguration(OwnDecoder.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(output.getAll()).doesNotContain(WARNING);
                });
    }

    @Test
    void isSilentWhenTheResourceServerIsDisabledByACustomizer(CapturedOutput output) {
        runner.withPropertyValues("prefab.security.require-audience=true")
                .withUserConfiguration(DisabledResourceServer.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(output.getAll()).doesNotContain(WARNING);
                });
    }

    @Configuration(proxyBeanMethods = false)
    static class OwnDecoder {
        @Bean
        JwtDecoder jwtDecoder() {
            return token -> Jwt.withTokenValue(token).header("alg", "none").claim("sub", "test").build();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class DisabledResourceServer {
        @Bean
        HttpSecurityCustomizer noJwt() {
            return http -> http.oauth2ResourceServer(AbstractHttpConfigurer::disable);
        }
    }
}
