package be.appify.prefab.security;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * The cross-origin policy of the default security chains, read from {@code prefab.security.cors.*}.
 *
 * <p>Without an allowed origin the policy is an empty {@link CorsConfiguration}: a cross-origin request, preflight
 * or not, is answered with {@code 403}. Same-origin requests are not affected. An application that needs more than
 * these properties offers defines its own {@link CorsConfigurationSource} bean, which replaces this policy.</p>
 */
final class CrossOriginSettings {
    static final String PREFIX = "prefab.security.cors";

    private static final List<String> DEFAULT_METHODS = List.of("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE");
    private static final List<String> DEFAULT_HEADERS = List.of("Authorization", "Content-Type", "Accept");
    private static final Duration DEFAULT_MAX_AGE = Duration.ofHours(1);

    private final Binder binder;

    CrossOriginSettings(Environment environment) {
        this.binder = Binder.get(environment);
    }

    /**
     * Builds the policy for every path.
     *
     * @return a source that allows the configured origins and denies all others
     * @throws IllegalStateException when credentials are allowed together with a wildcard origin
     */
    CorsConfigurationSource source() {
        var origins = list("allowed-origins", List.of());
        var configuration = new CorsConfiguration();
        if (!origins.isEmpty()) {
            configuration.setAllowedOrigins(origins);
            configuration.setAllowedMethods(list("allowed-methods", DEFAULT_METHODS));
            configuration.setAllowedHeaders(list("allowed-headers", DEFAULT_HEADERS));
            configuration.setExposedHeaders(list("exposed-headers", List.of()));
            configuration.setAllowCredentials(binder.bind(PREFIX + ".allow-credentials", Boolean.class).orElse(false));
            configuration.setMaxAge(binder.bind(PREFIX + ".max-age", Duration.class).orElse(DEFAULT_MAX_AGE));
            validate(configuration);
        }
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    private void validate(CorsConfiguration configuration) {
        try {
            configuration.validateAllowCredentials();
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(PREFIX + ".allow-credentials=true cannot be combined with the wildcard "
                    + "origin '*' in " + PREFIX + ".allowed-origins: list the exact origins instead.", e);
        }
    }

    private List<String> list(String name, List<String> fallback) {
        return binder.bind(PREFIX + "." + name, Bindable.listOf(String.class)).orElse(fallback);
    }
}
