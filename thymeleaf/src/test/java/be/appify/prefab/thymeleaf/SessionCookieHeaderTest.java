package be.appify.prefab.thymeleaf;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import org.junit.jupiter.api.Test;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServer;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

/** The {@code Set-Cookie} header that a real servlet container writes for the session. */
class SessionCookieHeaderTest {

    @Test
    void theContainerWritesTheHardenedSessionCookie() throws Exception {
        assertThat(sessionCookie(new MockEnvironment()))
                .contains("JSESSIONID=", "Secure", "HttpOnly", "SameSite=Lax");
    }

    @Test
    void anApplicationCanRelaxTheCookieForLocalDevelopment() throws Exception {
        assertThat(sessionCookie(new MockEnvironment().withProperty("server.servlet.session.cookie.secure", "false")))
                .contains("HttpOnly", "SameSite=Lax")
                .doesNotContain("Secure");
    }

    private static String sessionCookie(MockEnvironment environment) throws Exception {
        var factory = new TomcatServletWebServerFactory(0);
        new SessionCookieDefaults(environment).customize(factory);
        WebServer server = factory.getWebServer(servletContext -> servletContext
                .addServlet("session", new HttpServlet() {
                    @Override
                    protected void doGet(HttpServletRequest request,
                            HttpServletResponse response) {
                        request.getSession(true);
                    }
                }).addMapping("/"));
        server.start();
        try {
            var request = HttpRequest.newBuilder(URI.create("http://localhost:" + server.getPort() + "/")).build();
            var response = HttpClient.newHttpClient().send(request, BodyHandlers.discarding());
            return response.headers().firstValue("Set-Cookie").orElseThrow();
        } finally {
            server.stop();
        }
    }
}
