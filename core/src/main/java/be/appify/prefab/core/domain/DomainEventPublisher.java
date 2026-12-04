package be.appify.prefab.core.domain;

import be.appify.prefab.core.api.PrefabInternal;

/** Publisher for domain events. */
@PrefabInternal
public abstract class DomainEventPublisher {

    private static volatile DomainEventPublisher instance;

    /** Constructs a new DomainEventPublisher. */
    public DomainEventPublisher() {
    }

    /**
     * Registers the active publisher instance. Called by framework infrastructure on startup.
     *
     * @param publisher the publisher to register
     */
    public static void setInstance(DomainEventPublisher publisher) {
        instance = publisher;
    }

    /**
     * Clears the active publisher instance. Called by framework infrastructure on shutdown
     * and by test infrastructure after each test.
     */
    public static void reset() {
        instance = null;
    }

    /**
     * Returns the active publisher instance, or {@code null} when no publisher is registered.
     *
     * @return the active publisher, or {@code null}
     */
    public static DomainEventPublisher getInstance() {
        return instance;
    }

    /**
     * Dispatches an event received through a bound {@link EventPublisher}.
     *
     * @param event the event to dispatch
     */
    public abstract void dispatch(Object event);
}
