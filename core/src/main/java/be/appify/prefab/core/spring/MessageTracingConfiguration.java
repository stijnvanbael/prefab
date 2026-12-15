package be.appify.prefab.core.spring;

import be.appify.prefab.core.messaging.MessageTracing;
import io.micrometer.observation.ObservationRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * Provides the {@link MessageTracing} that publishers use to carry the trace context of the application's tracing
 * bridge over a message broker.
 *
 * <p>It records into the application's {@link ObservationRegistry}. An application without one, or without a tracing
 * bridge, publishes the same messages as before.</p>
 */
@AutoConfiguration
public class MessageTracingConfiguration {
    /** Constructs a new MessageTracingConfiguration. */
    public MessageTracingConfiguration() {
    }

    /**
     * Registers the support publishers use to continue a trace across a message broker.
     *
     * @param registry
     *         the registry the publish observations are recorded in, if the application has one
     * @return the tracing support
     */
    @Bean
    @ConditionalOnMissingBean
    MessageTracing messageTracing(ObjectProvider<ObservationRegistry> registry) {
        return new MessageTracing(registry.getIfAvailable(() -> ObservationRegistry.NOOP));
    }
}
