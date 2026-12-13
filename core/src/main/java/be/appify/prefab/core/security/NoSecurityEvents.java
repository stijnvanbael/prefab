package be.appify.prefab.core.security;

/** Records nothing. */
final class NoSecurityEvents implements SecurityEvents {
    static final NoSecurityEvents INSTANCE = new NoSecurityEvents();

    private NoSecurityEvents() {
    }

    @Override
    public void rejected(SecurityEventType type, RequestTarget target, String client) {
        // Nothing to record
    }

    @Override
    public void toolCall(ToolCall call) {
        // Nothing to record
    }
}
