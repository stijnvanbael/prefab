package be.appify.prefab.rest;

import be.appify.prefab.core.diagnostics.PrefabConfigurationException;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.env.Environment;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.RestController;

/**
 * Reports REST endpoints that nothing protects.
 *
 * <p>Without {@code prefab-security} every endpoint is reachable anonymously, and forgetting that one dependency
 * ships an open API. Once all beans exist, this check looks for REST controllers of the application and for a
 * {@code SecurityFilterChain}. When there are endpoints and no chain, it logs one warning, or fails the startup when
 * {@value #REQUIRE_AUTHENTICATION} is {@code true}. An application that is public on purpose, or secured outside
 * Spring Security, sets {@value #PUBLIC_API} to silence both.</p>
 *
 * <p>Any {@code SecurityFilterChain} counts, whether it comes from {@code prefab-security}, from Spring Boot's own
 * auto-configuration or from the application. The check does not inspect which paths a chain matches.</p>
 */
class EndpointSecurityCheck implements SmartInitializingSingleton {
    static final String REQUIRE_AUTHENTICATION = "prefab.security.require-authentication";
    static final String PUBLIC_API = "prefab.security.public-api";

    private static final Logger log = LoggerFactory.getLogger(EndpointSecurityCheck.class);
    private static final String FILTER_CHAIN = "org.springframework.security.web.SecurityFilterChain";
    private static final List<String> FRAMEWORK_PACKAGES = List.of(
            "org.springframework.", "org.springdoc.", "io.github.wimdeblauwe.", "be.appify.prefab.asyncapi.");

    private final ListableBeanFactory beanFactory;
    private final Environment environment;

    EndpointSecurityCheck(ListableBeanFactory beanFactory, Environment environment) {
        this.beanFactory = beanFactory;
        this.environment = environment;
    }

    @Override
    public void afterSingletonsInstantiated() {
        if (isPublicOnPurpose() || !hasEndpoints() || hasFilterChain()) {
            return;
        }
        var description = describeProblem();
        var action = describeAction();
        if (environment.getProperty(REQUIRE_AUTHENTICATION, Boolean.class, false)) {
            throw new PrefabConfigurationException(description, action);
        }
        log.warn("{} {} Set {}=true to turn this warning into a startup failure.", description, action,
                REQUIRE_AUTHENTICATION);
    }

    private boolean isPublicOnPurpose() {
        return environment.getProperty(PUBLIC_API, Boolean.class, false);
    }

    private boolean hasEndpoints() {
        return Stream.of(beanFactory.getBeanNamesForAnnotation(RestController.class))
                .map(beanFactory::getType)
                .anyMatch(type -> type != null && !isFrameworkType(type));
    }

    private static boolean isFrameworkType(Class<?> type) {
        return FRAMEWORK_PACKAGES.stream().anyMatch(type.getName()::startsWith);
    }

    private boolean hasFilterChain() {
        return filterChainType()
                .map(type -> beanFactory.getBeanNamesForType(type, true, false).length > 0)
                .orElse(false);
    }

    private Optional<Class<?>> filterChainType() {
        var classLoader = ClassUtils.getDefaultClassLoader();
        return ClassUtils.isPresent(FILTER_CHAIN, classLoader)
                ? Optional.of(ClassUtils.resolveClassName(FILTER_CHAIN, classLoader))
                : Optional.empty();
    }

    private String describeProblem() {
        var cause = filterChainType().isPresent()
                ? "Spring Security is on the classpath, but the application context has no SecurityFilterChain"
                : "Spring Security is not on the classpath";
        return "The application has REST endpoints that anyone can call without authenticating: " + cause + ".";
    }

    private static String describeAction() {
        return "Add the prefab-security dependency, which requires authentication for every endpoint, or define a "
                + "SecurityFilterChain bean. If the API is public on purpose, or secured outside the application "
                + "(a gateway, for example), declare that with " + PUBLIC_API + "=true.";
    }
}
