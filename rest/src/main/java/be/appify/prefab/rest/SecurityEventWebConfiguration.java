package be.appify.prefab.rest;

import be.appify.prefab.core.security.RequestTargetResolver;
import be.appify.prefab.core.security.SecurityEvents;
import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Records the rejected requests to the REST endpoints as security events, and lets other modules find the endpoint a
 * request is aimed at.
 *
 * <p>Active when the application has {@link SecurityEvents}, which {@code prefab-core} registers unless
 * {@code prefab.security.events.enabled=false}.</p>
 */
@AutoConfiguration(afterName = "be.appify.prefab.core.security.SecurityEventsConfiguration")
@ConditionalOnBean({PrefabCoreConfiguration.class, SecurityEvents.class})
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class SecurityEventWebConfiguration implements WebMvcConfigurer {
    private final SecurityEvents events;

    /**
     * Creates the configuration.
     *
     * @param events
     *         the recorder of security events
     */
    public SecurityEventWebConfiguration(SecurityEvents events) {
        this.events = events;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SecurityEventInterceptor(events)).order(Ordered.HIGHEST_PRECEDENCE);
    }

    /**
     * Registers the resolver that attributes requests rejected before dispatch to a controller method.
     *
     * @param handlerMappings
     *         the Spring MVC mappings of annotated controllers
     * @return the resolver
     */
    @Bean
    @ConditionalOnMissingBean
    RequestTargetResolver requestTargetResolver(ObjectProvider<RequestMappingHandlerMapping> handlerMappings) {
        return new HandlerMappingRequestTargetResolver(handlerMappings);
    }
}
