package be.appify.prefab.core.internal;

import io.micrometer.observation.ObservationRegistry;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * Makes sure the {@link ObservationRegistry} that generated services and event consumers observe with exists.
 *
 * <p>Spring Boot registers the registry (with the application's handlers and filters) when its observation
 * auto-configuration is on the classpath, which Actuator brings in. An application without it still starts: this
 * registry has no handlers, so an observation records nothing and costs next to nothing until the application adds a
 * handler or a meter registry.</p>
 */
@AutoConfiguration(
        afterName = "org.springframework.boot.micrometer.observation.autoconfigure.ObservationAutoConfiguration")
@ConditionalOnClass(ObservationRegistry.class)
public class ObservationConfiguration {

    /** Constructs a new ObservationConfiguration. */
    public ObservationConfiguration() {
    }

    /**
     * Registers an empty registry when the application has none.
     *
     * @return a registry without handlers
     */
    @Bean
    @ConditionalOnMissingBean
    public ObservationRegistry observationRegistry() {
        return ObservationRegistry.create();
    }
}
