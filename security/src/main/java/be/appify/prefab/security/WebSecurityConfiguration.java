package be.appify.prefab.security;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.CsrfConfigurer;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.resource.OAuth2ResourceServerConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

import static org.springframework.security.config.Customizer.withDefaults;

/**
 * Configuration class for web security settings.
 */
@AutoConfiguration(beforeName = "org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnClass(SecurityFilterChain.class)
@ConditionalOnBean(type = "be.appify.prefab.core.spring.PrefabCoreConfiguration")
@EnableWebSecurity
@EnableMethodSecurity
public class WebSecurityConfiguration {

    WebSecurityConfiguration() {
    }

    /**
     * Configures cookie-authenticated Thymeleaf pages separately from the stateless bearer-token API.
     * CSRF stays enabled for browser forms; the login and OAuth2 callback endpoints remain public.
     *
     * @param http        the security builder
     * @param customizers additional path-scoped rules
     * @return the UI filter chain
     * @throws Exception when the chain cannot be built
     */
    @Bean("prefabThymeleafSecurityFilterChain")
    @Order(Ordered.HIGHEST_PRECEDENCE + 10)
    @ConditionalOnClass(name = "org.thymeleaf.spring6.SpringTemplateEngine")
    @ConditionalOnMissingBean(name = "prefabThymeleafSecurityFilterChain")
    SecurityFilterChain prefabThymeleafSecurityFilterChain(
            HttpSecurity http,
            ObjectProvider<HttpSecurityCustomizer> customizers,
            ObjectProvider<ClientRegistrationRepository> clientRegistrations
    ) throws Exception {
        http.securityMatcher("/ui/**", "/login", "/logout", "/oauth2/**", "/login/oauth2/**")
                .csrf(withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .formLogin(withDefaults())
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'self'; frame-ancestors 'none'"))
                        .referrerPolicy(rp -> rp.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN)));
        if (clientRegistrations.getIfAvailable() != null) {
            http.oauth2Login(withDefaults());
        }
        applyCustomizers(http, customizers);
        http.authorizeHttpRequests(auth -> auth
                .requestMatchers("/login", "/oauth2/**", "/login/oauth2/**").permitAll()
                .anyRequest().authenticated());
        return http.build();
    }

    /**
     * Configures a stateless OAuth2 security filter chain that:
     * <ul>
     *   <li>Disables CSRF — safe because {@link SessionCreationPolicy#STATELESS} prevents session cookies from being issued.</li>
     *   <li>Enforces {@code STATELESS} session management to prevent accidental session creation.</li>
     *   <li>Supports both browser OAuth2 login and programmatic API access via Bearer tokens.</li>
     *   <li>Adds restrictive security response headers (CSP, Referrer-Policy).</li>
     *   <li>Applies all registered {@link HttpSecurityCustomizer} beans before the authenticated fallback rule.</li>
     *   <li>Serves only the Actuator {@code health} endpoint anonymously. The OpenAPI document, Swagger UI, AsyncAPI
     *       document and every other Actuator endpoint require authentication; {@code prefab.security.public-docs=true}
     *       opens the documentation for a local setup.</li>
     * </ul>
     * <p>
     * Adopters who embed a Swagger UI must loosen the {@code Content-Security-Policy} (e.g. allow {@code 'unsafe-inline'} for styles).
     * To replace this catch-all chain, define a {@link SecurityFilterChain} bean named {@code rootSecurityFilterChain}.
     * The legacy replacement name {@code securityFilterChain} still works.
     * Use distinct names for additional path-scoped chains.
     * </p>
     */
    @Bean("rootSecurityFilterChain")
    @ConditionalOnMissingBean(name = {"rootSecurityFilterChain", "securityFilterChain"})
    SecurityFilterChain rootSecurityFilterChain(
            HttpSecurity http,
            ObjectProvider<HttpSecurityCustomizer> customizers,
            JwtAudienceCheck audienceCheck,
            Environment environment
    ) throws Exception {
        http.csrf(CsrfConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .oauth2ResourceServer(rs -> rs.jwt(withDefaults()))
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'self'; frame-ancestors 'none'"))
                        .referrerPolicy(rp -> rp.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN)));
        applyCustomizers(http, customizers);
        if (http.getConfigurer(OAuth2ResourceServerConfigurer.class) != null) {
            audienceCheck.verify();
        }
        var anonymous = new AnonymousAccess(environment);
        anonymous.warnAboutExposure();
        http.authorizeHttpRequests(auth -> {
            auth.requestMatchers(anonymous.paths().toArray(String[]::new)).permitAll();
            auth.anyRequest().authenticated();
        });
        return http.build();
    }

    /**
     * Checks that the JWT resource server validates the audience of access tokens.
     *
     * @param beanFactory the bean factory to inspect for application-defined decoders
     * @param environment the environment with the audience and {@code prefab.security.*} properties
     * @return the check
     */
    @Bean
    static JwtAudienceCheck prefabJwtAudienceCheck(ConfigurableListableBeanFactory beanFactory, Environment environment) {
        return new JwtAudienceCheck(beanFactory, environment);
    }

    void applyCustomizers(HttpSecurity http, ObjectProvider<HttpSecurityCustomizer> customizers) throws Exception {
        for (var customizer : customizers.orderedStream().toList()) {
            customizer.customize(http);
        }
    }
}
