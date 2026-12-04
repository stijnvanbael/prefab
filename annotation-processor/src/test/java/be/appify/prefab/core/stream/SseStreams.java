package be.appify.prefab.core.stream;

import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Compile-time stub for generated REST controller tests that do not depend on prefab-rest. */
public final class SseStreams {
    private SseStreams() {
    }

    public static SseEmitter subscribe(StreamPublisher publisher, String id) {
        throw new UnsupportedOperationException("This stub only supports generated-source compilation");
    }
}
