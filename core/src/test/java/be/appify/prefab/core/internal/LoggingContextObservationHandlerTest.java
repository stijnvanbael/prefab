package be.appify.prefab.core.internal;

import be.appify.prefab.core.tenant.TenantContextProvider;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoggingContextObservationHandlerTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ObservationConfiguration.class))
            .withBean(TenantContextProvider.class, () -> () -> Optional.of("tenant-1"));

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void aServiceOperationCarriesTheAggregateAndOperation() {
        runner.run(context -> {
            var registry = context.getBean(ObservationRegistry.class);

            var seen = serviceOperation(registry, () -> MDC.getCopyOfContextMap());

            assertThat(seen)
                    .containsEntry("prefab.aggregate", "Order")
                    .containsEntry("prefab.operation", "cancel")
                    .doesNotContainKeys("prefab.event", "prefab.topic", "prefab.aggregateId", "prefab.tenant");
        });
    }

    @Test
    void anEventConsumerCarriesTheAggregateEventTypeAndTopic() {
        runner.run(context -> {
            var registry = context.getBean(ObservationRegistry.class);
            var observation = Observation.createNotStarted("prefab.event.consume", registry)
                    .lowCardinalityKeyValue("aggregate", "Order")
                    .lowCardinalityKeyValue("event.type", "com.example.OrderPlaced")
                    .lowCardinalityKeyValue("topic", "orders");

            var seen = observation.observe(() -> MDC.getCopyOfContextMap());

            assertThat(seen)
                    .containsEntry("prefab.aggregate", "Order")
                    .containsEntry("prefab.event", "com.example.OrderPlaced")
                    .containsEntry("prefab.topic", "orders")
                    .doesNotContainKey("prefab.operation");
        });
    }

    @Test
    void identifiersAreLeftOutUnlessTheApplicationOptsIn() {
        runner.run(context -> {
            var registry = context.getBean(ObservationRegistry.class);

            var seen = serviceOperation(registry, () -> MDC.getCopyOfContextMap());

            assertThat(seen).doesNotContainKeys("prefab.aggregateId", "prefab.tenant");
        });
    }

    @Test
    void theAggregateIdIsAddedWhenTheApplicationOptsIn() {
        runner.withPropertyValues("prefab.logging.context.aggregate-id=true").run(context -> {
            var registry = context.getBean(ObservationRegistry.class);

            var seen = serviceOperation(registry, () -> MDC.getCopyOfContextMap());

            assertThat(seen).containsEntry("prefab.aggregateId", "order-1").doesNotContainKey("prefab.tenant");
        });
    }

    @Test
    void theTenantIsAddedWhenTheApplicationOptsIn() {
        runner.withPropertyValues("prefab.logging.context.tenant=true").run(context -> {
            var registry = context.getBean(ObservationRegistry.class);

            var seen = serviceOperation(registry, () -> MDC.getCopyOfContextMap());

            assertThat(seen).containsEntry("prefab.tenant", "tenant-1").doesNotContainKey("prefab.aggregateId");
        });
    }

    @Test
    void anOperationWithoutATenantLeavesTheTenantOut() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(ObservationConfiguration.class))
                .withBean(TenantContextProvider.class, () -> Optional::empty)
                .withPropertyValues("prefab.logging.context.tenant=true")
                .run(context -> {
                    var seen = serviceOperation(context.getBean(ObservationRegistry.class),
                            () -> MDC.getCopyOfContextMap());

                    assertThat(seen).doesNotContainKey("prefab.tenant");
                });
    }

    @Test
    void previousValuesAreRestoredAfterTheCall() {
        runner.run(context -> {
            MDC.put("prefab.aggregate", "Outer");
            MDC.put("app.requestId", "r-1");

            serviceOperation(context.getBean(ObservationRegistry.class), () -> null);

            assertThat(MDC.getCopyOfContextMap())
                    .containsExactlyInAnyOrderEntriesOf(Map.of("prefab.aggregate", "Outer", "app.requestId", "r-1"));
        });
    }

    @Test
    void previousValuesAreRestoredWhenTheCallThrows() {
        runner.run(context -> {
            var registry = context.getBean(ObservationRegistry.class);
            MDC.put("prefab.operation", "outer");

            assertThatThrownBy(() -> serviceOperation(registry, () -> {
                throw new IllegalStateException("boom");
            })).isInstanceOf(IllegalStateException.class);

            assertThat(MDC.getCopyOfContextMap()).containsExactlyEntriesOf(Map.of("prefab.operation", "outer"));
        });
    }

    @Test
    void nestedCallsSeeTheirOwnValuesAndRestoreTheOuterOnes() {
        runner.run(context -> {
            var registry = context.getBean(ObservationRegistry.class);
            var seen = new HashMap<String, String>();

            Observation.createNotStarted("prefab.service.operation", registry)
                    .lowCardinalityKeyValue("aggregate", "Order")
                    .lowCardinalityKeyValue("operation", "place")
                    .observe(() -> {
                        Observation.createNotStarted("prefab.service.operation", registry)
                                .lowCardinalityKeyValue("aggregate", "Invoice")
                                .lowCardinalityKeyValue("operation", "issue")
                                .observe(() -> seen.put("inner", MDC.get("prefab.aggregate")));
                        seen.put("after", MDC.get("prefab.aggregate") + "." + MDC.get("prefab.operation"));
                    });

            assertThat(seen).containsEntry("inner", "Invoice").containsEntry("after", "Order.place");
            assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
        });
    }

    @Test
    void otherObservationsAreLeftAlone() {
        runner.run(context -> {
            var seen = Observation.createNotStarted("http.server.requests", context.getBean(ObservationRegistry.class))
                    .lowCardinalityKeyValue("aggregate", "Order")
                    .observe(() -> MDC.getCopyOfContextMap());

            assertThat(seen).isNullOrEmpty();
        });
    }

    @Test
    void theLoggingContextCanBeTurnedOff() {
        runner.withPropertyValues("prefab.logging.context.enabled=false").run(context -> {
            assertThat(context).doesNotHaveBean(LoggingContextObservationHandler.class);

            var seen = serviceOperation(context.getBean(ObservationRegistry.class), () -> MDC.getCopyOfContextMap());

            assertThat(seen).isNullOrEmpty();
        });
    }

    private static <T> T serviceOperation(ObservationRegistry registry, Supplier<T> call) {
        var observation = Observation.createNotStarted("prefab.service.operation", registry)
                .lowCardinalityKeyValue("aggregate", "Order")
                .lowCardinalityKeyValue("operation", "cancel");
        observation.getContext().put("prefab.aggregateId", "order-1");
        observation.start();
        try {
            return call.get();
        } finally {
            observation.stop();
        }
    }
}
