package be.appify.prefab.rest;

import be.appify.prefab.core.diagnostics.PrefabConfigurationException;
import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.assertj.ApplicationContextAssertProvider;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.web.DefaultSecurityFilterChain;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class EndpointSecurityCheckTest {
    private static final String WARNING = "REST endpoints that anyone can call";

    @Test
    void warnsOnceWhenEndpointsHaveNoSecurity(CapturedOutput output) {
        runner().withUserConfiguration(Endpoints.class)
                .withClassLoader(new FilteredClassLoader(SecurityFilterChain.class))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(output.getAll().split(WARNING, -1)).hasSize(2);
                    assertThat(output.getAll())
                            .contains("Spring Security is not on the classpath")
                            .contains("prefab-security")
                            .contains("prefab.security.public-api=true")
                            .contains("prefab.security.require-authentication=true");
                });
    }

    @Test
    void namesTheMissingFilterChainWhenSpringSecurityIsPresent(CapturedOutput output) {
        runner().withUserConfiguration(Endpoints.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(output.getAll()).contains("the application context has no SecurityFilterChain");
                });
    }

    @Test
    void failsTheStartupInStrictMode() {
        runner().withUserConfiguration(Endpoints.class)
                .withPropertyValues("prefab.security.require-authentication=true")
                .run(context -> assertThat(context).getFailure()
                        .isInstanceOf(PrefabConfigurationException.class)
                        .hasMessageContaining("prefab-security")
                        .hasMessageContaining("prefab.security.public-api=true"));
    }

    @Test
    void staysSilentWhenAFilterChainProtectsTheEndpoints(CapturedOutput output) {
        runner().withUserConfiguration(Endpoints.class, Chain.class)
                .withPropertyValues("prefab.security.require-authentication=true")
                .run(context -> assertSilent(context, output));
    }

    @Test
    void staysSilentWhenTheApplicationIsPublicOnPurpose(CapturedOutput output) {
        runner().withUserConfiguration(Endpoints.class)
                .withPropertyValues("prefab.security.require-authentication=true", "prefab.security.public-api=true")
                .run(context -> assertSilent(context, output));
    }

    @Test
    void staysSilentWithoutEndpoints(CapturedOutput output) {
        runner().withPropertyValues("prefab.security.require-authentication=true")
                .run(context -> assertSilent(context, output));
    }

    @Test
    void doesNothingInAnApplicationWithoutServlets(CapturedOutput output) {
        new ApplicationContextRunner()
                .withUserConfiguration(PrefabCoreConfiguration.class, Endpoints.class)
                .withBean(JsonMapper.class, () -> JsonMapper.builder().build())
                .withConfiguration(AutoConfigurations.of(PrefabRestAutoConfiguration.class))
                .withPropertyValues("prefab.security.require-authentication=true")
                .run(context -> assertSilent(context, output));
    }

    private static void assertSilent(ApplicationContextAssertProvider<?, ?> context, CapturedOutput output) {
        assertThat(context.getStartupFailure()).isNull();
        assertThat(output.getAll()).doesNotContain(WARNING);
    }

    private static WebApplicationContextRunner runner() {
        return new WebApplicationContextRunner()
                .withUserConfiguration(PrefabCoreConfiguration.class)
                .withBean(JsonMapper.class, () -> JsonMapper.builder().build())
                .withConfiguration(AutoConfigurations.of(PrefabRestAutoConfiguration.class));
    }

    @Configuration(proxyBeanMethods = false)
    static class Endpoints {
        @Bean
        Controller controller() {
            return new Controller();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class Chain {
        @Bean
        SecurityFilterChain chain() {
            return new DefaultSecurityFilterChain(AnyRequestMatcher.INSTANCE);
        }
    }

    @RestController
    static class Controller {
        @GetMapping("/things")
        String things() {
            return "things";
        }
    }
}
