package be.appify.prefab.security;

import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

/**
 * The response headers that both default chains send, so that an application does not depend on the implicit defaults
 * of Spring Security or on its own configuration.
 *
 * <p>{@code Strict-Transport-Security} is explicit but, like Spring Security's own, written only on requests that the
 * server sees as secure. Behind a TLS-terminating proxy that needs forwarded-header support, for example
 * {@code server.forward-headers-strategy=framework}.</p>
 */
final class BrowserHeaders {
    static final String CONTENT_SECURITY_POLICY = "default-src 'self'; frame-ancestors 'none'";
    static final String PERMISSIONS_POLICY = "accelerometer=(), autoplay=(), camera=(), display-capture=(), "
            + "geolocation=(), gyroscope=(), magnetometer=(), microphone=(), midi=(), payment=(), usb=()";
    static final long HSTS_MAX_AGE_SECONDS = 31_536_000L;

    private BrowserHeaders() {
    }

    /**
     * Applies the baseline headers.
     *
     * @param headers the headers configurer of a chain
     */
    static void apply(HeadersConfigurer<?> headers) {
        headers.contentSecurityPolicy(csp -> csp.policyDirectives(CONTENT_SECURITY_POLICY))
                .referrerPolicy(rp -> rp.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                .permissionsPolicyHeader(pp -> pp.policy(PERMISSIONS_POLICY))
                .httpStrictTransportSecurity(hsts -> hsts
                        .maxAgeInSeconds(HSTS_MAX_AGE_SECONDS)
                        .includeSubDomains(true));
    }
}
