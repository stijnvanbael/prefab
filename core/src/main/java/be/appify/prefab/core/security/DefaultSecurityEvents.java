package be.appify.prefab.core.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

/**
 * Writes security events to the {@code prefab.security.events} logger and counts them.
 *
 * <p>Rejections that are suspicious in themselves (authentication failure, access denial, rate limit) are logged at
 * {@code WARN}, the others at {@code INFO}. A tool call that changes data is logged at {@code INFO}, a read at
 * {@code DEBUG}; the counter counts both.</p>
 */
final class DefaultSecurityEvents implements SecurityEvents {
    static final String LOGGER_NAME = "prefab.security.events";
    private static final String REJECTED = "rejected";
    private static final String TOOL_CALL = "tool-call";

    private final Logger log = LoggerFactory.getLogger(LOGGER_NAME);
    private final PrincipalPseudonymizer pseudonymizer;
    private final SecurityEventMetrics metrics;

    DefaultSecurityEvents(PrincipalPseudonymizer pseudonymizer, SecurityEventMetrics metrics) {
        this.pseudonymizer = pseudonymizer;
        this.metrics = metrics;
    }

    @Override
    public void rejected(SecurityEventType type, RequestTarget target, String client) {
        metrics.count(type.key(), target.aggregate(), target.operation(), REJECTED);
        var principal = pseudonymizer.of(client);
        log.atLevel(type.warning() ? Level.WARN : Level.INFO)
                .addKeyValue("type", type.key())
                .addKeyValue("aggregate", target.aggregate())
                .addKeyValue("operation", target.operation())
                .addKeyValue("principal", principal)
                .log("Security event {} on {}.{} by principal {}",
                        type.key(), target.aggregate(), target.operation(), principal);
    }

    @Override
    public void toolCall(ToolCall call) {
        var aggregate = LogValue.clean(call.aggregate());
        var operation = LogValue.clean(call.operation());
        var outcome = call.outcome().key();
        metrics.count(TOOL_CALL, aggregate, operation, outcome);
        var principal = pseudonymizer.of(call.principal());
        log.atLevel(call.kind().mutating() ? Level.INFO : Level.DEBUG)
                .addKeyValue("type", TOOL_CALL)
                .addKeyValue("tool", LogValue.clean(call.tool()))
                .addKeyValue("aggregate", aggregate)
                .addKeyValue("operation", operation)
                .addKeyValue("kind", call.kind().key())
                .addKeyValue("outcome", outcome)
                .addKeyValue("principal", principal)
                .addKeyValue("clientId", LogValue.clean(call.clientId()))
                .addKeyValue("requestId", LogValue.clean(call.requestId()))
                .log("Security event {} of tool {} ({}) on {}.{}: {} by principal {}",
                        TOOL_CALL, LogValue.clean(call.tool()), call.kind().key(), aggregate, operation, outcome,
                        principal);
    }
}
