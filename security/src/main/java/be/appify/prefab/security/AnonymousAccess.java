package be.appify.prefab.security;

import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;

/**
 * The paths that the default API chain serves without authentication, apart from what the application permits in an
 * {@link HttpSecurityCustomizer}.
 *
 * <p>The health endpoint of Actuator is always anonymous, so that a load balancer or an orchestrator can probe the
 * application; no other Actuator endpoint is. The API documentation (OpenAPI document, Swagger UI and AsyncAPI document)
 * is a complete map of the API and is anonymous only with {@value #PUBLIC_DOCS}{@code =true}, meant for a local or
 * development setup.</p>
 */
final class AnonymousAccess {
    static final String PUBLIC_DOCS = "prefab.security.public-docs";

    private static final Logger log = LoggerFactory.getLogger(AnonymousAccess.class);
    private static final String ACTUATOR_BASE_PATH = "management.endpoints.web.base-path";
    private static final String HEALTH_SHOW_DETAILS = "management.endpoint.health.show-details";
    private static final String HEALTH_SHOW_COMPONENTS = "management.endpoint.health.show-components";
    private static final String API_DOCS_PATH = "springdoc.api-docs.path";
    private static final String SWAGGER_UI_PATH = "springdoc.swagger-ui.path";

    private final Environment environment;

    AnonymousAccess(Environment environment) {
        this.environment = environment;
    }

    /**
     * Returns the request patterns that need no authentication.
     *
     * @return the patterns of the health endpoint, plus those of the API documentation when it is public
     */
    List<String> paths() {
        var paths = new ArrayList<>(healthPaths());
        if (docsArePublic()) {
            paths.addAll(documentationPaths());
        }
        return List.copyOf(paths);
    }

    /** Logs a warning for a setting that makes the anonymous paths reveal more than the default. */
    void warnAboutExposure() {
        if (docsArePublic()) {
            log.warn("{}=true: the OpenAPI document, Swagger UI and AsyncAPI document are reachable without "
                    + "authentication. They describe every endpoint of the API; use this only locally or while "
                    + "developing.", PUBLIC_DOCS);
        }
        if (isAlways(HEALTH_SHOW_DETAILS) || isAlways(HEALTH_SHOW_COMPONENTS)) {
            log.warn("The health endpoint is anonymous and {} or {} is 'always', so anyone can read the details of "
                    + "the health checks. Use 'when-authorized' to show them to authenticated users only.",
                    HEALTH_SHOW_DETAILS, HEALTH_SHOW_COMPONENTS);
        }
    }

    private boolean docsArePublic() {
        return environment.getProperty(PUBLIC_DOCS, Boolean.class, false);
    }

    private boolean isAlways(String property) {
        return "always".equalsIgnoreCase(environment.getProperty(property, ""));
    }

    private List<String> healthPaths() {
        var base = normalize(environment.getProperty(ACTUATOR_BASE_PATH, "/actuator"));
        return List.of(base + "/health", base + "/health/**");
    }

    private List<String> documentationPaths() {
        var apiDocs = normalize(environment.getProperty(API_DOCS_PATH, "/v3/api-docs"));
        var swaggerUi = normalize(environment.getProperty(SWAGGER_UI_PATH, "/swagger-ui.html"));
        return List.of(apiDocs, apiDocs + "/**", swaggerUi, "/swagger-ui/**", "/async-api", "/async-api/**");
    }

    private static String normalize(String path) {
        var withSlash = path.startsWith("/") ? path : "/" + path;
        return withSlash.length() > 1 && withSlash.endsWith("/")
                ? withSlash.substring(0, withSlash.length() - 1)
                : withSlash;
    }
}
