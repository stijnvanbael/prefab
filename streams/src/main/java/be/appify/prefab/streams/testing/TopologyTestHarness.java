package be.appify.prefab.streams.testing;

import be.appify.prefab.core.api.CallOnly;
import be.appify.prefab.core.api.Implementable;
import be.appify.prefab.streams.PrefabStreams;
import java.util.ServiceLoader;

/**
 * Backend-specific test environment: declares topologies on its {@link #streams()} and runs them in-process.
 *
 * <p>Implementations are provided by a {@link Factory}, registered through {@link ServiceLoader}.
 */
@CallOnly
public interface TopologyTestHarness {

    /**
     * The streams to declare the topology under test on.
     *
     * @return the streams
     */
    PrefabStreams streams();

    /**
     * Starts the topology that was declared on {@link #streams()} so far.
     *
     * @return the running session
     */
    TopologySession start();

    /**
     * Creates a harness for the backend that is available on the classpath.
     *
     * @param appId the application id, used to derive topic names
     * @return a new harness
     * @throws IllegalStateException when no backend is available
     */
    static TopologyTestHarness create(String appId) {
        return create(appId, false);
    }

    /**
     * Creates a harness for the backend that is available on the classpath.
     *
     * @param appId   the application id, used to derive topic names
     * @param tracing whether message and correlation IDs are tracked
     * @return a new harness
     * @throws IllegalStateException when no backend is available
     */
    static TopologyTestHarness create(String appId, boolean tracing) {
        return ServiceLoader.load(Factory.class).findFirst()
                .orElseThrow(() -> new IllegalStateException("No TopologyTestHarness.Factory found on the classpath"))
                .create(appId, tracing);
    }

    /**
     * Creates a harness for the requested backend.
     *
     * @param backend the backend name
     * @param appId the application id, used to derive topic names
     * @param tracing whether message and correlation IDs are tracked
     * @return a new harness
     * @throws IllegalStateException when no matching backend is available
     */
    static TopologyTestHarness create(String backend, String appId, boolean tracing) {
        if (backend == null || backend.isBlank()) {
            throw new IllegalArgumentException("backend must not be blank");
        }
        var selectedBackend = backend.strip();
        return ServiceLoader.load(Factory.class).stream()
                .map(ServiceLoader.Provider::get)
                .filter(factory -> factory.backendName().equalsIgnoreCase(selectedBackend))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "No TopologyTestHarness.Factory found for backend '%s'".formatted(backend)))
                .create(appId, tracing);
    }

    /** Creates harnesses for one backend. */
    @Implementable
    interface Factory {
        /**
         * Returns the backend name used to explicitly select this factory.
         *
         * <p>Factories that do not override this method remain available through the default factory selection.
         *
         * @return the backend name
         */
        default String backendName() {
            return getClass().getName();
        }

        /**
         * Creates a harness.
         *
         * @param appId the application id, used to derive topic names
         * @return a new harness
         */
        default TopologyTestHarness create(String appId) {
            return create(appId, false);
        }

        /**
         * Creates a harness.
         *
         * @param appId   the application id, used to derive topic names
         * @param tracing whether message and correlation IDs are tracked
         * @return a new harness
         */
        TopologyTestHarness create(String appId, boolean tracing);
    }
}
