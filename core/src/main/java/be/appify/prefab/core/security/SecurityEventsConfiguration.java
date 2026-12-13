package be.appify.prefab.core.security;

import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

/**
 * Registers the {@link SecurityEvents} that log and count rejected requests and tool calls.
 *
 * <p>On by default; {@code prefab.security.events.enabled=false} turns it off. Pseudonyms of principals use the key
 * {@code prefab.security.events.pseudonym-key}. Without one a random key is generated at startup, so pseudonyms are
 * stable within one application instance until it restarts; set the key to follow a principal across restarts and
 * instances. A {@link SecurityEvents} bean of the application replaces this one. The counter
 * {@code prefab.security.events} is registered only when Micrometer's {@code MeterRegistry} is available.</p>
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "prefab.security.events", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SecurityEventsConfiguration {
    private static final Logger log = LoggerFactory.getLogger(SecurityEventsConfiguration.class);

    /** Constructs a new SecurityEventsConfiguration. */
    public SecurityEventsConfiguration() {
    }

    /**
     * Registers the recorder.
     *
     * @param environment
     *         the environment with the {@code prefab.security.events.*} properties
     * @param metrics
     *         the counter, absent when Micrometer is not on the classpath
     * @return the recorder
     */
    @Bean
    @ConditionalOnMissingBean
    public SecurityEvents securityEvents(Environment environment, ObjectProvider<SecurityEventMetrics> metrics) {
        var key = environment.getProperty("prefab.security.events.pseudonym-key");
        PrincipalPseudonymizer pseudonymizer;
        if (StringUtils.hasText(key)) {
            pseudonymizer = PrincipalPseudonymizer.withKey(key);
        } else {
            log.info("prefab.security.events.pseudonym-key is not set: principal pseudonyms in security events "
                    + "change when the application restarts and differ between instances");
            pseudonymizer = PrincipalPseudonymizer.random();
        }
        return new DefaultSecurityEvents(pseudonymizer, metrics.getIfAvailable(SecurityEventMetrics::none));
    }

    /** Counts events with Micrometer. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(MeterRegistry.class)
    static class MicrometerConfiguration {

        @Bean
        @ConditionalOnMissingBean
        SecurityEventMetrics securityEventMetrics(ObjectProvider<MeterRegistry> registry) {
            return new MicrometerSecurityEventMetrics(registry);
        }
    }
}
