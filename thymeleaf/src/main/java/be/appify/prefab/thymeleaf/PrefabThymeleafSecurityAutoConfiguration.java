package be.appify.prefab.thymeleaf;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.boot.web.server.servlet.ConfigurableServletWebServerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.security.access.expression.method.MethodSecurityExpressionHandler;
import org.thymeleaf.spring6.SpringTemplateEngine;

/**
 * Bridges generated screen visibility checks to the application's Method Security configuration.
 */
@AutoConfiguration(afterName = "be.appify.prefab.security.WebSecurityConfiguration")
@ConditionalOnClass({SpringTemplateEngine.class, MethodSecurityExpressionHandler.class})
public class PrefabThymeleafSecurityAutoConfiguration {

    /**
     * Makes the session cookie of the Thymeleaf pages {@code Secure}, {@code HttpOnly} and {@code SameSite=Lax}
     * unless the application configures {@code server.servlet.session.cookie.*} itself.
     *
     * @return the customizer of the embedded servlet container
     */
    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnClass(ConfigurableServletWebServerFactory.class)
    @ConditionalOnMissingBean(SessionCookieDefaults.class)
    WebServerFactoryCustomizer<ConfigurableServletWebServerFactory> prefabSessionCookieDefaults(Environment environment) {
        return new SessionCookieDefaults(environment);
    }

    @Bean
    @ConditionalOnBean(MethodSecurityExpressionHandler.class)
    @ConditionalOnMissingBean(ScreenAuthorization.class)
    ScreenAuthorization prefabScreenAuthorization(MethodSecurityExpressionHandler expressionHandler) {
        return new SpringMethodSecurityScreenAuthorization(expressionHandler);
    }
}
