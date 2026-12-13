package be.appify.prefab.core.security;

import be.appify.prefab.core.api.PrefabApi;
import java.util.Objects;

/**
 * One call of an MCP tool, as the security event of the MCP frontend records it (decision-031).
 *
 * <p>The event holds identifiers only. Arguments, results and the client name that a client declares in
 * {@code initialize} are not part of it, so they cannot end up in a log or a metric. The {@code principal} is the raw
 * name of the caller; {@link SecurityEvents} replaces it by a pseudonym before anything is written.</p>
 *
 * @param tool
 *         the name of the tool, a value from the application's model
 * @param aggregate
 *         the aggregate the tool operates on
 * @param operation
 *         the operation the tool maps to
 * @param kind
 *         what the call does to the data
 * @param outcome
 *         how the call ended
 * @param principal
 *         the name of the authenticated principal, or the client key of an anonymous caller
 * @param clientId
 *         the OAuth client id of the access token ({@code azp} or {@code client_id}), empty when there is none
 * @param requestId
 *         the JSON-RPC request id, empty when there is none
 */
@PrefabApi
public record ToolCall(
        String tool,
        String aggregate,
        String operation,
        ToolKind kind,
        ToolOutcome outcome,
        String principal,
        String clientId,
        String requestId
) {

    /** Makes sure the mandatory values are present and the optional ones are not {@code null}. */
    public ToolCall {
        Objects.requireNonNull(tool, "tool");
        Objects.requireNonNull(aggregate, "aggregate");
        Objects.requireNonNull(operation, "operation");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(outcome, "outcome");
        Objects.requireNonNull(principal, "principal");
        clientId = clientId == null ? "" : clientId;
        requestId = requestId == null ? "" : requestId;
    }

    @Override
    public String toString() {
        return "ToolCall[tool=%s, aggregate=%s, operation=%s, kind=%s, outcome=%s]"
                .formatted(tool, aggregate, operation, kind, outcome);
    }
}
