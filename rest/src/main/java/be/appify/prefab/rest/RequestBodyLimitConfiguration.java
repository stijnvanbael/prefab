package be.appify.prefab.rest;

import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;
import org.springframework.util.unit.DataSize;

/**
 * Limits the size of request bodies with {@code prefab.request.max-body-size} (default {@code 10MB}).
 *
 * <p>The default equals Spring's default for a whole multipart request, so a legitimate upload is never refused by
 * this limit but not by Spring's.</p>
 */
@AutoConfiguration
@ConditionalOnBean(PrefabCoreConfiguration.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class RequestBodyLimitConfiguration {
    private static final DataSize DEFAULT_MAX_BODY_SIZE = DataSize.ofMegabytes(10);

    /** Constructs a new RequestBodyLimitConfiguration. */
    public RequestBodyLimitConfiguration() {
    }

    /**
     * Registers the filter that enforces the limit, ahead of the security filter chain, so that an oversized body
     * of an unauthenticated client is not read.
     *
     * @param environment
     *         the environment with the {@code prefab.request.max-body-size} property
     * @return the filter registration
     */
    @Bean
    FilterRegistrationBean<RequestBodyLimitFilter> prefabRequestBodyLimitFilter(Environment environment) {
        var maxBodySize = Binder.get(environment).bind("prefab.request.max-body-size", DataSize.class)
                .orElse(DEFAULT_MAX_BODY_SIZE);
        if (maxBodySize.toBytes() < 1) {
            throw new IllegalArgumentException(
                    "prefab.request.max-body-size must be positive but was %s".formatted(maxBodySize));
        }
        var registration = new FilterRegistrationBean<>(new RequestBodyLimitFilter(maxBodySize));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
        return registration;
    }
}
