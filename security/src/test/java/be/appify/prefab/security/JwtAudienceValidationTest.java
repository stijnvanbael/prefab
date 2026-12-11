package be.appify.prefab.security;

import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import jakarta.servlet.Filter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

/** Runs real signed tokens through Prefab's default API chain with Spring Boot's JWT decoder. */
class JwtAudienceValidationTest {
    private static final String AUDIENCE = "orders-api";
    private static RSAKey key;

    @TempDir
    Path directory;

    @BeforeAll
    static void generateKey() throws Exception {
        key = new RSAKeyGenerator(2048).generate();
    }

    @Test
    void rejectsATokenIssuedForAnotherApplication() throws Exception {
        run(chain -> assertThat(call(chain, bearer("billing-api"))).isEqualTo(401));
    }

    @Test
    void acceptsATokenIssuedForThisApplication() throws Exception {
        run(chain -> assertThat(call(chain, bearer(AUDIENCE))).isEqualTo(200));
    }

    @Test
    void rejectsARequestWithoutToken() throws Exception {
        run(chain -> assertThat(call(chain, null)).isEqualTo(401));
    }

    private void run(ThrowingAssertion assertion) throws Exception {
        var publicKey = directory.resolve("public.pem");
        Files.writeString(publicKey, "-----BEGIN PUBLIC KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(key.toRSAPublicKey().getEncoded())
                + "\n-----END PUBLIC KEY-----\n");
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        WebSecurityConfiguration.class, OAuth2ResourceServerAutoConfiguration.class))
                .withInitializer(context -> context.getBeanFactory().registerSingleton(
                        "prefabCoreConfiguration", new PrefabCoreConfiguration()))
                .withPropertyValues(
                        "spring.security.oauth2.resourceserver.jwt.public-key-location=file:" + publicKey,
                        "spring.security.oauth2.resourceserver.jwt.audiences=" + AUDIENCE,
                        "prefab.security.require-audience=true")
                .run(context -> {
                    if (context.getStartupFailure() != null) {
                        throw new AssertionError("Context failed to start", context.getStartupFailure());
                    }
                    assertion.accept(context.getBean("springSecurityFilterChain", Filter.class));
                });
    }

    /** Sends a request through the security filter chain; a request that gets through is answered with 200. */
    private static int call(Filter springSecurityFilterChain, String authorization) throws Exception {
        var request = new MockHttpServletRequest("GET", "/ping");
        request.setServletPath("/ping");
        if (authorization != null) {
            request.addHeader(HttpHeaders.AUTHORIZATION, authorization);
        }
        var response = new MockHttpServletResponse();
        springSecurityFilterChain.doFilter(request, response, (req, res) -> response.setStatus(200));
        return response.getStatus();
    }

    private static String bearer(String audience) {
        var now = Instant.now();
        var claims = JwtClaimsSet.builder()
                .subject("user")
                .audience(List.of(audience))
                .issuedAt(now)
                .expiresAt(now.plusSeconds(300))
                .build();
        var encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
        var header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        return "Bearer " + encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    @FunctionalInterface
    private interface ThrowingAssertion {
        void accept(Filter filter) throws Exception;
    }
}
