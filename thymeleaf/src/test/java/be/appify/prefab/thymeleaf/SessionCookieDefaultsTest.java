package be.appify.prefab.thymeleaf;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.web.server.Cookie;
import org.springframework.boot.web.server.Cookie.SameSite;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.boot.web.server.servlet.ConfigurableServletWebServerFactory;
import org.springframework.boot.web.server.servlet.Session;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class SessionCookieDefaultsTest {

    @Test
    void marksTheSessionCookieSecureHttpOnlyAndSameSiteLax() {
        var cookie = customized(new MockEnvironment());

        assertThat(cookie.getSecure()).isTrue();
        assertThat(cookie.getHttpOnly()).isTrue();
        assertThat(cookie.getSameSite()).isEqualTo(SameSite.LAX);
    }

    @Test
    void keepsWhatTheApplicationConfiguredExplicitly() {
        var cookie = customized(new MockEnvironment()
                .withProperty("server.servlet.session.cookie.secure", "false")
                .withProperty("server.servlet.session.cookie.same-site", "strict"));

        assertThat(cookie.getSecure()).isFalse();
        assertThat(cookie.getSameSite()).isEqualTo(SameSite.STRICT);
        assertThat(cookie.getHttpOnly()).isTrue();
    }

    @Test
    void keepsTheOtherSessionSettings() {
        var session = sessionAfter(new MockEnvironment()
                .withProperty("server.servlet.session.cookie.name", "PREFAB")
                .withProperty("server.servlet.session.timeout", "5m"));

        assertThat(session.getCookie().getName()).isEqualTo("PREFAB");
        assertThat(session.getTimeout()).hasMinutes(5);
    }

    @Test
    void runsAfterTheCustomizersThatBindServerProperties() {
        assertThat(new SessionCookieDefaults(new MockEnvironment()).getOrder()).isEqualTo(Integer.MAX_VALUE);
    }

    @Test
    void theAutoConfigurationRegistersTheCustomizer() {
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(PrefabThymeleafSecurityAutoConfiguration.class))
                .run(context -> assertThat(context)
                        .hasSingleBean(WebServerFactoryCustomizer.class)
                        .getBean("prefabSessionCookieDefaults").isInstanceOf(SessionCookieDefaults.class));
    }

    @Test
    void theAutoConfigurationBacksOffForAnApplicationCustomizer() {
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(PrefabThymeleafSecurityAutoConfiguration.class))
                .withBean("own", SessionCookieDefaults.class, () -> new SessionCookieDefaults(new MockEnvironment()))
                .run(context -> assertThat(context).doesNotHaveBean("prefabSessionCookieDefaults"));
    }

    private static Cookie customized(MockEnvironment environment) {
        return sessionAfter(environment).getCookie();
    }

    private static Session sessionAfter(MockEnvironment environment) {
        var factory = mock(ConfigurableServletWebServerFactory.class);
        new SessionCookieDefaults(environment).customize(factory);
        var session = ArgumentCaptor.forClass(Session.class);
        verify(factory).setSession(session.capture());
        return session.getValue();
    }
}
