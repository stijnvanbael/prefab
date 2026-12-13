package be.appify.prefab.core.security;

import be.appify.prefab.core.api.Implementable;
import be.appify.prefab.core.api.PrefabApi;

/**
 * Records the security events of the application: rejected requests and tool calls.
 *
 * <p>An event is written to the {@code prefab.security.events} logger as a structured log event (with the key-value
 * pairs {@code type}, {@code aggregate}, {@code operation}, {@code principal}) and counted in the Micrometer counter
 * {@code prefab.security.events} when a {@code MeterRegistry} is available. The principal is a pseudonym: a keyed
 * hash that is stable for one person, so a pattern can be followed without storing who it is. Tokens, passwords,
 * request bodies and other personal data are not parameters of this interface, so they cannot be recorded.</p>
 *
 * <p>Turn the recording off with {@code prefab.security.events.enabled=false}. Register a bean of your own to replace the
 * recorder, for example to forward the events to a SIEM; it then receives the same calls as the built-in one. The
 * MCP frontend calls {@link #toolCall(ToolCall)}.</p>
 */
@PrefabApi
@Implementable
public interface SecurityEvents {

    /**
     * Records a rejected request.
     *
     * @param type
     *         why the request was rejected
     * @param target
     *         the aggregate and operation the request was aimed at
     * @param client
     *         the client, as {@link ClientIdentity#of} names it; it is hashed before it is written
     */
    void rejected(SecurityEventType type, RequestTarget target, String client);

    /**
     * Records a tool call of the MCP frontend.
     *
     * @param call
     *         the call
     */
    void toolCall(ToolCall call);

    /**
     * Events that are not recorded.
     *
     * @return an instance that does nothing
     */
    static SecurityEvents none() {
        return NoSecurityEvents.INSTANCE;
    }
}
