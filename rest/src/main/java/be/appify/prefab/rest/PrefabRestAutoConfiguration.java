package be.appify.prefab.rest;

import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;

/**
 * Registers the optional REST frontend's validation and error mappings.
 */
@AutoConfiguration
@ConditionalOnBean(PrefabCoreConfiguration.class)
@Import({MultipartConstraintConfiguration.class, MultipartExceptionHandler.class,
        PrefabProblemExceptionHandler.class, PrefabOpenApiConfiguration.class})
public class PrefabRestAutoConfiguration {

    /**
     * Warns, or fails the startup in strict mode, when REST endpoints have no security filter chain.
     *
     * @param beanFactory the bean factory to inspect
     * @param environment the environment with the {@code prefab.security.*} properties
     * @return the check
     */
    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static EndpointSecurityCheck prefabEndpointSecurityCheck(ListableBeanFactory beanFactory, Environment environment) {
        return new EndpointSecurityCheck(beanFactory, environment);
    }
}
