package be.appify.prefab.test;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

import org.testcontainers.containers.GenericContainer;

/**
 * JVM-wide registry of the named test containers that every Spring context of a test run shares.
 *
 * <p>Testcontainers only shares a named container between two containers objects when reuse is enabled
 * ({@code TESTCONTAINERS_REUSE_ENABLE=true}). Without it, {@code withReuse(true)} is ignored: the second Spring
 * context held by the test context cache creates a container with the name of the first one and Docker answers 409.
 * The registry hands every context the container that is already running under that name, so sharing no longer
 * depends on reuse. A running container is never replaced, and therefore never removed, while it is in use.
 */
public final class SharedTestContainers {

    private static final ReentrantLock LOCK = new ReentrantLock();
    private static final Map<String, GenericContainer<?>> CONTAINERS = new HashMap<>();

    /** Label that makes the configured container name part of the Testcontainers reuse hash. */
    static final String CONTAINER_NAME_LABEL = "prefab.test.container-name";

    private SharedTestContainers() {
    }

    /**
     * Gives the container its Docker name and records that name as a label.
     *
     * <p>Testcontainers finds a reusable container by a hash of its create command. The name is not part of that
     * hash, so two builds configuring different names would still reuse the same running container, and removing
     * "its" container by name would break the other build. Labels are part of the hash, so the label keeps
     * containers with different names apart.
     *
     * @param container the container to name
     * @param containerName the Docker container name, without leading slash
     * @param <C> the container type
     * @return the same container
     */
    static <C extends GenericContainer<?>> C named(C container, String containerName) {
        container.withLabel(CONTAINER_NAME_LABEL, containerName);
        container.withCreateContainerCmdModifier(cmd -> cmd.withName(containerName));
        return container;
    }

    /**
     * Returns the running container registered under the name, or creates, starts and registers one.
     *
     * <p>Before creating a container, a stale Docker container with the same name (stopped, or created from
     * another image) is removed. The container is given the name (see {@link #named}), so callers must not set it
     * themselves. The returned container is already started; starting it again is a no-op, so
     * Spring's Testcontainers lifecycle can safely start it as well.
     *
     * @param containerName the Docker container name, without leading slash
     * @param image the image the container is expected to run
     * @param factory creates a configured, not yet started container
     * @param <C> the container type
     * @return the running container shared by every caller using the same name
     */
    public static <C extends GenericContainer<?>> C getOrStart(
            String containerName, String image, Supplier<C> factory) {
        return getOrStart(containerName, () -> TestContainerNameResolver.removeStaleContainer(containerName, image), factory);
    }

    static <C extends GenericContainer<?>> C getOrStart(
            String containerName, Runnable staleContainerRemover, Supplier<C> factory) {
        LOCK.lock();
        try {
            var existing = CONTAINERS.get(containerName);
            if (existing != null && existing.isRunning()) {
                @SuppressWarnings("unchecked")
                var shared = (C) existing;
                return shared;
            }
            staleContainerRemover.run();
            var container = named(factory.get(), containerName);
            container.start();
            CONTAINERS.put(containerName, container);
            return container;
        } finally {
            LOCK.unlock();
        }
    }
}
