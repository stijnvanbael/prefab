package be.appify.prefab.core.security;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.ObjectProvider;

/**
 * Counts security events in the {@code prefab.security.events} counter.
 *
 * <p>Every counter has the same tags ({@code type}, {@code aggregate}, {@code operation}, {@code outcome}), which
 * registries such as Prometheus require. All values come from the application's model or from fixed vocabularies; a
 * principal, client or request id is never a tag.</p>
 */
final class MicrometerSecurityEventMetrics implements SecurityEventMetrics {
    static final String COUNTER_NAME = "prefab.security.events";

    private final ObjectProvider<MeterRegistry> registry;

    MicrometerSecurityEventMetrics(ObjectProvider<MeterRegistry> registry) {
        this.registry = registry;
    }

    @Override
    public void count(String type, String aggregate, String operation, String outcome) {
        var meters = registry.getIfAvailable();
        if (meters != null) {
            meters.counter(COUNTER_NAME,
                    "type", type, "aggregate", aggregate, "operation", operation, "outcome", outcome).increment();
        }
    }
}
