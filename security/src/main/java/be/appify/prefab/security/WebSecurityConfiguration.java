package be.appify.prefab.security;

import be.appify.prefab.core.security.RequestTarget;
import be.appify.prefab.core.security.RequestTargetResolver;
import be.appify.prefab.core.security.SecurityEvents;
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
import org.springframework.security.config.annotation.web.configurers.CorsConfigurer;
import org.springframework.security.config.annotation.web.configurers.CsrfConfigurer;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.resource.OAuth2ResourceServerConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfigurationSource;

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
     * CSRF stays enabled for browser forms; the login and OAuth2 callback endpoints remain public. It sends the same
     * headers and applies the same cross-origin policy as the API chain.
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
            ObjectProvider<ClientRegistrationRepository> clientRegistrations,
            ObjectProvider<CorsConfigurationSource> corsSources,
            Environment environment
    ) throws Exception {
        http.securityMatcher("/ui/**", "/login", "/logout", "/oauth2/**", "/login/oauth2/**")
                .csrf(withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .formLogin(withDefaults())
                .headers(BrowserHeaders::apply);
        if (clientRegistrations.getIfAvailable() != null) {
            http.oauth2Login(withDefaults());
        }
        applyCustomizers(http, customizers);
        applyCrossOriginPolicy(http, corsSources, environment);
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
     *   <li>Adds restrictive security response headers (CSP, Referrer-Policy, Permissions-Policy, HSTS).</li>
     *   <li>Rejects cross-origin requests unless {@code prefab.security.cors.allowed-origins} lists the origin, the
     *       application defines a {@link CorsConfigurationSource} bean or an {@link HttpSecurityCustomizer} configures
     *       CORS itself.</li>
     *   <li>Applies all registered {@link HttpSecurityCustomizer} beans before the authenticated fallback rule.</li>
     *   <li>Records every {@code 401} and {@code 403} of the filter chain as a security event, with the same answer
     *       as before.</li>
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
            ObjectProvider<CorsConfigurationSource> corsSources,
            ObjectProvider<SecurityEvents> securityEvents,
            ObjectProvider<RequestTargetResolver> targetResolver,
            Environment environment
    ) throws Exception {
        var events = securityEvents.getIfAvailable(SecurityEvents::none);
        var resolver = targetResolver.getIfAvailable(() -> request -> RequestTarget.unknown());
        http.csrf(CsrfConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .oauth2ResourceServer(rs -> rs.jwt(withDefaults())
                        .authenticationEntryPoint(SecurityEventRecording.authenticationEntryPoint(events, resolver))
                        .accessDeniedHandler(SecurityEventRecording.accessDeniedHandler(events, resolver)))
                .headers(BrowserHeaders::apply);
        applyCustomizers(http, customizers);
        applyCrossOriginPolicy(http, corsSources, environment);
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

    /**
     * Denies cross-origin requests unless configured. An application that configured CORS itself in an
     * {@link HttpSecurityCustomizer} keeps full control, so a customizer that calls {@code http.cors(...)} is never
     * overridden by this default.
     */
    private static void applyCrossOriginPolicy(
            HttpSecurity http,
            ObjectProvider<CorsConfigurationSource> applicationSources,
            Environment environment
    ) throws Exception {
        if (http.getConfigurer(CorsConfigurer.class) == null) {
            var source = applicationSources.getIfUnique(() -> new CrossOriginSettings(environment).source());
            http.cors(cors -> cors.configurationSource(source));
        }
    }

    void applyCustomizers(HttpSecurity http, ObjectProvider<HttpSecurityCustomizer> customizers) throws Exception {
        for (var customizer : customizers.orderedStream().toList()) {
            customizer.customize(http);
        }
    }
}
