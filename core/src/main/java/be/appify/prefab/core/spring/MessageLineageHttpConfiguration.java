package be.appify.prefab.core.spring;

import be.appify.prefab.core.domain.MessageLineage;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;

/**
 * Configures lineage propagation for Spring-managed outbound HTTP clients.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(RestClient.class)
@ConditionalOnProperty(prefix = "prefab.lineage", name = "enabled", havingValue = "true")
public class MessageLineageHttpConfiguration {

    /**
     * Creates the lineage interceptor.
     */
    @Bean
    MessageLineageClientHttpRequestInterceptor messageLineageClientHttpRequestInterceptor(MessageLineage lineage) {
        return new MessageLineageClientHttpRequestInterceptor(lineage);
    }

    /**
     * Adds lineage propagation to Spring-managed HTTP client builders and templates.
     */
    @Bean
    static BeanPostProcessor messageLineageHttpClientPostProcessor(
            ObjectProvider<MessageLineageClientHttpRequestInterceptor> interceptors
    ) {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (!addToRestTemplate(bean, interceptors) && bean instanceof RestClient.Builder builder) {
                    builder.requestInterceptor(interceptors.getObject());
                }
                return bean;
            }
        };
    }

    /**
     * Keeps propagating lineage through {@link RestTemplate} beans of applications that have not moved to
     * {@link RestClient} yet. {@link RestTemplate} is deprecated for removal in Spring Framework 7, but it stays in
     * {@code spring-web} for the whole 7.x line and applications inject it, so lineage must not silently stop for them.
     * Remove this together with the Spring Framework release that removes {@link RestTemplate}.
     *
     * @return whether the bean is a {@link RestTemplate}
     */
    @SuppressWarnings("removal")
    private static boolean addToRestTemplate(
            Object bean,
            ObjectProvider<MessageLineageClientHttpRequestInterceptor> interceptors
    ) {
        if (!(bean instanceof RestTemplate template)) {
            return false;
        }
        var interceptor = interceptors.getObject();
        if (!template.getInterceptors().contains(interceptor)) {
            template.getInterceptors().add(interceptor);
        }
        return true;
    }
}
