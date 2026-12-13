package be.appify.prefab.core.security;

import be.appify.prefab.core.logging.LogCapture;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.slf4j.LoggerFactory;
import org.slf4j.event.KeyValuePair;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

import static org.assertj.core.api.Assertions.assertThat;

class DefaultSecurityEventsTest {
    private static final RequestTarget ORDER_GET = new RequestTarget("Order", "getById");
    private static final PrincipalPseudonymizer PSEUDONYMIZER = PrincipalPseudonymizer.withKey("test-key");

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final DefaultSecurityEvents events = new DefaultSecurityEvents(
            PSEUDONYMIZER, new MicrometerSecurityEventMetrics(providerOf(meters)));
    private LogCapture log;

    @BeforeEach
    void captureLog() {
        log = LogCapture.of(DefaultSecurityEvents.LOGGER_NAME);
    }

    @AfterEach
    void releaseLog() {
        log.close();
    }

    @ParameterizedTest
    @EnumSource(SecurityEventType.class)
    void logsEveryRejectionWithAggregateOperationAndPseudonymousPrincipal(SecurityEventType type) {
        events.rejected(type, ORDER_GET, "user:alice@example.com");

        assertThat(log.events()).hasSize(1);
        assertThat(fieldsOf(log.events().getFirst()))
                .containsEntry("type", type.key())
                .containsEntry("aggregate", "Order")
                .containsEntry("operation", "getById")
                .containsEntry("principal", PSEUDONYMIZER.of("user:alice@example.com"));
    }

    @Test
    void logsSuspiciousRejectionsAsWarningsAndTheRestAsInfo() {
        for (var type : SecurityEventType.values()) {
            events.rejected(type, ORDER_GET, "ip:10.0.0.1");
        }

        var levels = log.events().stream().collect(Collectors.toMap(
                event -> fieldsOf(event).get("type"), ILoggingEvent::getLevel));
        assertThat(levels)
                .containsEntry("authentication-failure", Level.WARN)
                .containsEntry("access-denied", Level.WARN)
                .containsEntry("rate-limited", Level.WARN)
                .containsEntry("not-found", Level.INFO)
                .containsEntry("validation-failed", Level.INFO);
    }

    @Test
    void neverWritesThePrincipalItself() {
        events.rejected(SecurityEventType.ACCESS_DENIED, ORDER_GET, "user:alice@example.com");
        events.rejected(SecurityEventType.RATE_LIMITED, ORDER_GET, "ip:203.0.113.7");

        assertThat(everythingWritten()).doesNotContain("alice", "example.com", "203.0.113.7");
    }

    @Test
    void countsEveryRejectionPerTypeAggregateAndOperation() {
        events.rejected(SecurityEventType.NOT_FOUND, ORDER_GET, "ip:1");
        events.rejected(SecurityEventType.NOT_FOUND, ORDER_GET, "ip:2");
        events.rejected(SecurityEventType.ACCESS_DENIED, new RequestTarget("Order", "cancel"), "ip:1");

        assertThat(meters.get("prefab.security.events")
                .tags("type", "not-found", "aggregate", "Order", "operation", "getById", "outcome", "rejected")
                .counter().count()).isEqualTo(2);
        assertThat(meters.get("prefab.security.events")
                .tags("type", "access-denied", "aggregate", "Order", "operation", "cancel", "outcome", "rejected")
                .counter().count()).isEqualTo(1);
    }

    @Test
    void tagsTheCounterWithTheSameFourKeysForEveryEvent() {
        events.rejected(SecurityEventType.NOT_FOUND, ORDER_GET, "user:alice");
        events.toolCall(toolCall(ToolKind.UPDATE, ToolOutcome.OK, "client-1", "7"));

        assertThat(meters.getMeters()).hasSize(2).allSatisfy(meter -> assertThat(meter.getId().getTags())
                .extracting(Tag::getKey)
                .containsExactlyInAnyOrder("type", "aggregate", "operation", "outcome"));
    }

    @Test
    void logsAToolCallWithItsOutcomeClientAndRequestId() {
        events.toolCall(toolCall(ToolKind.DELETE, ToolOutcome.DENIED, "agent-client", "42"));

        var event = log.events().getFirst();
        assertThat(event.getLevel()).isEqualTo(Level.INFO);
        assertThat(fieldsOf(event))
                .containsEntry("type", "tool-call")
                .containsEntry("tool", "deleteOrder")
                .containsEntry("aggregate", "Order")
                .containsEntry("operation", "delete")
                .containsEntry("kind", "delete")
                .containsEntry("outcome", "denied")
                .containsEntry("clientId", "agent-client")
                .containsEntry("requestId", "42")
                .containsEntry("principal", PSEUDONYMIZER.of("user:alice"));
    }

    @Test
    void countsAToolCallPerOutcome() {
        events.toolCall(toolCall(ToolKind.DELETE, ToolOutcome.DENIED, "agent-client", "1"));
        events.toolCall(toolCall(ToolKind.DELETE, ToolOutcome.DENIED, "agent-client", "2"));

        assertThat(meters.get("prefab.security.events")
                .tags("type", "tool-call", "operation", "delete", "outcome", "denied")
                .counter().count()).isEqualTo(2);
    }

    @Test
    void logsAReadingToolCallAtDebugAndCountsItAlways() {
        var logger = (ch.qos.logback.classic.Logger) LoggerFactory.getLogger(DefaultSecurityEvents.LOGGER_NAME);
        logger.setLevel(Level.DEBUG);

        events.toolCall(toolCall(ToolKind.READ, ToolOutcome.OK, "agent-client", "1"));

        assertThat(log.events()).singleElement().extracting(ILoggingEvent::getLevel).isEqualTo(Level.DEBUG);
        assertThat(meters.get("prefab.security.events").tags("type", "tool-call", "outcome", "ok")
                .counter().count()).isEqualTo(1);
    }

    @Test
    void doesNotLogAReadingToolCallAtTheDefaultLevelButStillCountsIt() {
        events.toolCall(toolCall(ToolKind.READ, ToolOutcome.OK, "agent-client", "1"));

        assertThat(log.events()).isEmpty();
        assertThat(meters.get("prefab.security.events").counter().count()).isEqualTo(1);
    }

    @Test
    void neverWritesThePrincipalOfAToolCall() {
        events.toolCall(toolCall(ToolKind.CREATE, ToolOutcome.OK, "agent-client", "1"));

        assertThat(everythingWritten()).doesNotContain("alice");
    }

    @Test
    void stripsControlCharactersAndCutsLongValuesOfAToolCall() {
        events.toolCall(toolCall(ToolKind.UPDATE, ToolOutcome.OK, "evil\nWARN forged line\r", "x".repeat(500)));

        var fields = fieldsOf(log.events().getFirst());
        assertThat(fields.get("clientId")).doesNotContain("\n", "\r");
        assertThat(fields.get("requestId")).hasSize(64);
    }

    @Test
    void worksWithoutAMeterRegistry() {
        var withoutMeters = new DefaultSecurityEvents(PrincipalPseudonymizer.random(), SecurityEventMetrics.none());

        withoutMeters.rejected(SecurityEventType.NOT_FOUND, ORDER_GET, "ip:1");

        assertThat(log.events()).hasSize(1);
    }

    private static ToolCall toolCall(ToolKind kind, ToolOutcome outcome, String clientId, String requestId) {
        return new ToolCall("deleteOrder", "Order", "delete", kind, outcome, "user:alice", clientId, requestId);
    }

    private static Map<String, String> fieldsOf(ILoggingEvent event) {
        return event.getKeyValuePairs().stream().collect(Collectors.toMap(
                pair -> pair.key, pair -> String.valueOf(pair.value)));
    }

    private String everythingWritten() {
        return log.events().stream()
                .map(event -> event.getFormattedMessage() + " " + event.getKeyValuePairs().stream()
                        .map(KeyValuePair::toString).collect(Collectors.joining(" ")))
                .collect(Collectors.joining("\n"));
    }

    private static ObjectProvider<MeterRegistry> providerOf(MeterRegistry registry) {
        var factory = new StaticListableBeanFactory();
        factory.addBean("registry", registry);
        return factory.getBeanProvider(MeterRegistry.class);
    }
}
