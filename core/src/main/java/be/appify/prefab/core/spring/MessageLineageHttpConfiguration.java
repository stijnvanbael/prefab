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
@ConditionalOnClass({RestClient.class, RestTemplate.class})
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
    @SuppressWarnings("removal")
    static BeanPostProcessor messageLineageHttpClientPostProcessor(
            ObjectProvider<MessageLineageClientHttpRequestInterceptor> interceptors
    ) {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (bean instanceof RestTemplate template) {
                    var interceptor = interceptors.getObject();
                    if (!template.getInterceptors().contains(interceptor)) {
                        template.getInterceptors().add(interceptor);
                    }
                } else if (bean instanceof RestClient.Builder builder) {
                    builder.requestInterceptor(interceptors.getObject());
                }
                return bean;
            }
        };
    }
}
