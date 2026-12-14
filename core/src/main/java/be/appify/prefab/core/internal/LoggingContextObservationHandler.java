package be.appify.prefab.core.internal;

import io.micrometer.common.KeyValue;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.MDC;

/**
 * Puts the aggregate, operation and event of a generated service operation or event consumer in the SLF4J MDC for
 * the duration of the call, so that every log line written inside it says what it belongs to.
 *
 * <p>The values are the low-cardinality tags of the observation (aggregate, operation, event type and topic), so the
 * keys stay aligned with the metrics and traces. The aggregate ID and the tenant ID can be personal data, so they
 * are only added when the application opts in. The values that were in the MDC before the call are restored when
 * the observation stops, also when the call throws, so nested calls behave.</p>
 */
public final class LoggingContextObservationHandler implements ObservationHandler<Observation.Context> {
    /** MDC key of the aggregate. */
    public static final String MDC_AGGREGATE = "prefab.aggregate";
    /** MDC key of the operation. */
    public static final String MDC_OPERATION = "prefab.operation";
    /** MDC key of the event type of a consumer. */
    public static final String MDC_EVENT = "prefab.event";
    /** MDC key of the topic of a consumer. */
    public static final String MDC_TOPIC = "prefab.topic";
    /** MDC key of the ID of the aggregate an operation targets. Opt-in. */
    public static final String MDC_AGGREGATE_ID = "prefab.aggregateId";
    /** MDC key of the current tenant. Opt-in. */
    public static final String MDC_TENANT = "prefab.tenant";

    /** Key under which generated code stores the aggregate ID on the observation context. */
    public static final String AGGREGATE_ID_CONTEXT_KEY = "prefab.aggregateId";

    private static final String SERVICE_OBSERVATION = "prefab.service.operation";
    private static final String CONSUMER_OBSERVATION = "prefab.event.consume";
    private static final String PREVIOUS_CONTEXT_KEY = "prefab.loggingContext.previous";

    private final boolean includeAggregateId;
    private final Supplier<Optional<String>> tenant;

    /**
     * Creates the handler.
     *
     * @param includeAggregateId
     *         whether to add the ID of the targeted aggregate
     * @param tenant
     *         the current tenant to add, or {@code Optional::empty} to leave the tenant out
     */
    public LoggingContextObservationHandler(boolean includeAggregateId, Supplier<Optional<String>> tenant) {
        this.includeAggregateId = includeAggregateId;
        this.tenant = tenant;
    }

    @Override
    public boolean supportsContext(Observation.Context context) {
        return SERVICE_OBSERVATION.equals(context.getName()) || CONSUMER_OBSERVATION.equals(context.getName());
    }

    @Override
    public void onStart(Observation.Context context) {
        var previous = new HashMap<String, Optional<String>>();
        values(context).forEach((key, value) -> {
            previous.put(key, Optional.ofNullable(MDC.get(key)));
            MDC.put(key, value);
        });
        context.put(PREVIOUS_CONTEXT_KEY, previous);
    }

    @Override
    public void onStop(Observation.Context context) {
        Map<String, Optional<String>> previous = context.get(PREVIOUS_CONTEXT_KEY);
        if (previous == null) {
            return;
        }
        previous.forEach((key, value) -> value.ifPresentOrElse(old -> MDC.put(key, old), () -> MDC.remove(key)));
    }

    private Map<String, String> values(Observation.Context context) {
        var values = new LinkedHashMap<String, String>();
        tag(context, "aggregate", MDC_AGGREGATE, values);
        tag(context, "operation", MDC_OPERATION, values);
        tag(context, "event.type", MDC_EVENT, values);
        tag(context, "topic", MDC_TOPIC, values);
        if (includeAggregateId) {
            Optional.ofNullable(context.<Object>get(AGGREGATE_ID_CONTEXT_KEY))
                    .ifPresent(id -> values.put(MDC_AGGREGATE_ID, id.toString()));
        }
        tenant.get().ifPresent(id -> values.put(MDC_TENANT, id));
        return values;
    }

    private static void tag(Observation.Context context, String tag, String mdcKey, Map<String, String> values) {
        Optional.ofNullable(context.getLowCardinalityKeyValue(tag))
                .map(KeyValue::getValue)
                .ifPresent(value -> values.put(mdcKey, value));
    }
}
