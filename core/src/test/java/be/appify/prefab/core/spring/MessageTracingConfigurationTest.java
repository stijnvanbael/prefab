package be.appify.prefab.core.spring;

import be.appify.prefab.core.messaging.MessageTracing;
import be.appify.prefab.core.messaging.TestTracing;
import io.micrometer.observation.ObservationRegistry;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class MessageTracingConfigurationTest {
    private static final MessageTracing.Destination DESTINATION =
            new MessageTracing.Destination("kafka", "orders", "shop.OrderPlaced");

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(MessageTracingConfiguration.class));

    @Test
    void publishersTraceWithTheRegistryOfTheApplication() {
        var tracing = new TestTracing();

        runner.withBean(ObservationRegistry.class, tracing::registry).run(context ->
                assertThat(published(context.getBean(MessageTracing.class))).containsKey(TestTracing.TRACE_HEADER));
    }

    @Test
    void publishersAddNoTraceContextWhenTheApplicationHasNoRegistry() {
        runner.run(context -> assertThat(published(context.getBean(MessageTracing.class))).isEmpty());
    }

    @Test
    void keepsTheTracingOfTheApplication() {
        var applicationTracing = MessageTracing.disabled();

        runner.withBean(MessageTracing.class, () -> applicationTracing).run(context ->
                assertThat(context.getBean(MessageTracing.class)).isSameAs(applicationTracing));
    }

    private static Map<String, String> published(MessageTracing messageTracing) {
        var received = new AtomicReference<Map<String, String>>();
        messageTracing.publish(DESTINATION, received::set);
        return received.get();
    }
}
