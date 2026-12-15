package be.appify.prefab.core.internal;

import be.appify.prefab.core.messaging.MessageTracing;
import be.appify.prefab.core.tenant.TenantContextProvider;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.observation.ObservationRegistry;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * Makes sure the {@link ObservationRegistry} that generated services and event consumers observe with exists.
 *
 * <p>Spring Boot registers the registry (with the application's handlers and filters) when its observation
 * auto-configuration is on the classpath, which Actuator brings in. An application without it still starts: this
 * registry has no handlers, so an observation records nothing and costs next to nothing until the application adds a
 * handler or a meter registry.</p>
 *
 * <p>It also registers the {@link LoggingContextObservationHandler}, which puts the aggregate, operation and event of
 * the observed call in the logging MDC. {@code prefab.logging.context.enabled=false} turns that off, and
 * {@code prefab.logging.context.aggregate-id} and {@code prefab.logging.context.tenant} add the identifiers that can
 * be personal data.</p>
 *
 * <p>Finally it registers the {@link MessageTracing} that publishers use to carry the trace context of the
 * application's tracing bridge over a message broker.</p>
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
    public ObservationRegistry observationRegistry(ObjectProvider<ObservationHandler<?>> handlers) {
        var registry = ObservationRegistry.create();
        handlers.orderedStream().forEach(registry.observationConfig()::observationHandler);
        return registry;
    }

    /**
     * Registers the support publishers use to continue a trace across a message broker.
     *
     * @param registry
     *         the registry the publish observations are recorded in
     * @return the tracing support
     */
    @Bean
    @ConditionalOnMissingBean
    public MessageTracing messageTracing(ObservationRegistry registry) {
        return new MessageTracing(registry);
    }

    /**
     * Registers the handler that mirrors the observation tags in the logging MDC.
     *
     * @param includeAggregateId
     *         whether to add the ID of the targeted aggregate
     * @param includeTenant
     *         whether to add the current tenant
     * @param tenantContextProvider
     *         the provider of the current tenant
     * @return the handler
     */
    @Bean
    @ConditionalOnProperty(prefix = "prefab.logging.context", name = "enabled", havingValue = "true",
            matchIfMissing = true)
    public LoggingContextObservationHandler loggingContextObservationHandler(
            @Value("${prefab.logging.context.aggregate-id:false}") boolean includeAggregateId,
            @Value("${prefab.logging.context.tenant:false}") boolean includeTenant,
            ObjectProvider<TenantContextProvider> tenantContextProvider
    ) {
        return new LoggingContextObservationHandler(includeAggregateId, includeTenant
                ? () -> tenantContextProvider.getIfAvailable(() -> Optional::empty).currentTenantId()
                : Optional::empty);
    }
}
