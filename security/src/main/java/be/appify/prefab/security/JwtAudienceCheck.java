package be.appify.prefab.security;

import be.appify.prefab.core.diagnostics.PrefabConfigurationException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;
import org.springframework.security.oauth2.jwt.JwtDecoder;

/**
 * Reports a JWT resource server that accepts tokens issued for another application.
 *
 * <p>The default chain validates the signature, the expiry and, when {@code issuer-uri} is set, the issuer. Without an
 * audience it still accepts a token that the same identity provider issued for a different application. When the chain
 * validates JWTs with Spring Boot's decoder and {@value #AUDIENCES} is empty, this check logs one warning, or fails the
 * startup when {@value #REQUIRE_AUDIENCE} is {@code true}.</p>
 *
 * <p>An application that defines its own {@link JwtDecoder} bean owns the token validation and is not checked.</p>
 */
class JwtAudienceCheck {
    static final String REQUIRE_AUDIENCE = "prefab.security.require-audience";
    static final String AUDIENCES = "spring.security.oauth2.resourceserver.jwt.audiences";

    private static final Logger log = LoggerFactory.getLogger(JwtAudienceCheck.class);
    private static final String SPRING_PACKAGE = "org.springframework.";

    private final ConfigurableListableBeanFactory beanFactory;
    private final Environment environment;

    JwtAudienceCheck(ConfigurableListableBeanFactory beanFactory, Environment environment) {
        this.beanFactory = beanFactory;
        this.environment = environment;
    }

    /** Warns, or fails in strict mode, when Spring Boot's JWT decoder has no audience to validate. */
    void verify() {
        if (hasApplicationDecoder() || hasAudience()) {
            return;
        }
        var description = "The JWT resource server accepts access tokens that the identity provider issued for "
                + "another application: " + AUDIENCES + " is not set.";
        var action = "Set " + AUDIENCES + " to the audience of this application (the aud claim of its tokens), or "
                + "define a JwtDecoder bean that validates the audience.";
        if (environment.getProperty(REQUIRE_AUDIENCE, Boolean.class, false)) {
            throw new PrefabConfigurationException(description, action);
        }
        log.warn("{} {} Set {}=true to turn this warning into a startup failure.", description, action,
                REQUIRE_AUDIENCE);
    }

    private boolean hasAudience() {
        return Binder.get(environment)
                .bind(AUDIENCES, Bindable.listOf(String.class))
                .orElse(List.of())
                .stream()
                .anyMatch(audience -> !audience.isBlank());
    }

    private boolean hasApplicationDecoder() {
        for (var name : beanFactory.getBeanNamesForType(JwtDecoder.class, true, false)) {
            if (!isDefinedBySpring(name)) {
                return true;
            }
        }
        return false;
    }

    private boolean isDefinedBySpring(String beanName) {
        if (!beanFactory.containsBeanDefinition(beanName)) {
            return false;
        }
        return beanFactory.getBeanDefinition(beanName) instanceof AnnotatedBeanDefinition annotated
                && annotated.getFactoryMethodMetadata() != null
                && annotated.getFactoryMethodMetadata().getDeclaringClassName().startsWith(SPRING_PACKAGE);
    }
}
