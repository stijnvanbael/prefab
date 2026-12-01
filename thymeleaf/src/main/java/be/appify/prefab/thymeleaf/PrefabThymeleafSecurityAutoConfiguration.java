package be.appify.prefab.thymeleaf;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.security.access.expression.method.MethodSecurityExpressionHandler;
import org.thymeleaf.spring6.SpringTemplateEngine;

/**
 * Bridges generated screen visibility checks to the application's Method Security configuration.
 */
@AutoConfiguration(afterName = "be.appify.prefab.core.security.WebSecurityConfiguration")
@ConditionalOnClass({SpringTemplateEngine.class, MethodSecurityExpressionHandler.class})
public class PrefabThymeleafSecurityAutoConfiguration {
    @Bean
    @ConditionalOnBean(MethodSecurityExpressionHandler.class)
    @ConditionalOnMissingBean(ScreenAuthorization.class)
    ScreenAuthorization prefabScreenAuthorization(MethodSecurityExpressionHandler expressionHandler) {
        return new SpringMethodSecurityScreenAuthorization(expressionHandler);
    }
}
