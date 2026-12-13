package be.appify.prefab.rest;

import be.appify.prefab.core.security.RequestTarget;
import be.appify.prefab.core.security.SecurityEventType;
import be.appify.prefab.core.security.SecurityEvents;
import be.appify.prefab.core.security.ToolCall;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** A {@link SecurityEvents} that remembers what it was asked to record, for tests. */
class RecordedSecurityEvents implements SecurityEvents {

    record Rejection(SecurityEventType type, RequestTarget target, String client) {
    }

    private final List<Rejection> rejections = new CopyOnWriteArrayList<>();

    @Override
    public void rejected(SecurityEventType type, RequestTarget target, String client) {
        rejections.add(new Rejection(type, target, client));
    }

    @Override
    public void toolCall(ToolCall call) {
        // Not used by the REST frontend
    }

    List<Rejection> rejections() {
        return List.copyOf(rejections);
    }

    void clear() {
        rejections.clear();
    }
}
