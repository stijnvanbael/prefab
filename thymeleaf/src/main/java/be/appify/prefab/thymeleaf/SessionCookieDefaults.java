package be.appify.prefab.thymeleaf;

import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.web.server.Cookie.SameSite;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.boot.web.server.servlet.ConfigurableServletWebServerFactory;
import org.springframework.boot.web.server.servlet.Session;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;

/**
 * Hardens the session cookie that the cookie-authenticated Thymeleaf chain relies on: {@code Secure}, {@code HttpOnly}
 * and {@code SameSite=Lax}.
 *
 * <p>Only attributes that the application has not set are filled in, so
 * {@code server.servlet.session.cookie.secure}, {@code .http-only} and {@code .same-site} still win. Over plain HTTP
 * a browser drops a {@code Secure} cookie (except on {@code localhost}); set
 * {@code server.servlet.session.cookie.secure=false} for a local setup without TLS.</p>
 */
final class SessionCookieDefaults implements WebServerFactoryCustomizer<ConfigurableServletWebServerFactory>, Ordered {
    private static final String SESSION_PREFIX = "server.servlet.session";

    private final Environment environment;

    SessionCookieDefaults(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void customize(ConfigurableServletWebServerFactory factory) {
        var session = Binder.get(environment).bind(SESSION_PREFIX, Session.class).orElseGet(Session::new);
        var cookie = session.getCookie();
        if (cookie.getSecure() == null) {
            cookie.setSecure(true);
        }
        if (cookie.getHttpOnly() == null) {
            cookie.setHttpOnly(true);
        }
        if (cookie.getSameSite() == null) {
            cookie.setSameSite(SameSite.LAX);
        }
        factory.setSession(session);
    }

    /** Runs after the customizer that copies {@code server.servlet.session.*}, so that this one has the last word. */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
