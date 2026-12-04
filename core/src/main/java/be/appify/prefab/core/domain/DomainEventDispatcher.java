package be.appify.prefab.core.domain;

import be.appify.prefab.core.api.PrefabInternal;

/**
 * Strategy interface for infrastructure adapters that can receive domain events directly,
 * bypassing the Spring {@code ApplicationEventPublisher} bus.
 *
 * <p>Implementations are discovered by {@code SpringDomainEventPublisher} at startup. For each
 * published event the publisher asks every dispatcher whether it {@link #canDispatch can handle}
 * the event type; if at least one matches the event is routed directly to all matching dispatchers
 * and the Spring event bus is skipped. Non-matching events (i.e. those not annotated with
 * {@code @Event} and therefore not registered in any infrastructure registry) continue to flow
 * through {@code ApplicationEventPublisher} unchanged.
 */
@PrefabInternal
public interface DomainEventDispatcher {

    /**
     * Returns {@code true} when this dispatcher is capable of handling events of the given type.
     *
     * @param eventType the runtime class of the event candidate
     * @return {@code true} if this dispatcher should receive events of that type
     */
    boolean canDispatch(Class<?> eventType);

    /**
     * Checks a concrete event binding rather than its erased class.
     *
     * @param eventType concrete event token
     * @return whether the binding belongs to this dispatcher
     */
    default boolean canDispatch(EventType<?> eventType) {
        return canDispatch(eventType.rawType());
    }


    /**
     * Dispatches the event to the specified topic overrides instead of the topics that are
     * registered for the event type.
     *
     * <p>When {@code topicOverrides} is empty this falls back to the standard dispatch configured in @Event.
     *
     * <p>Implementations should override this method to honour the supplied topics rather than
     * querying the registry.
     *
     * @param event          the domain event to dispatch
     * @param topicOverrides zero or more topic names to use in place of the registered topics;
     *                       passing an empty array will dispatch to the topics as configured in @Event
     */
    void dispatch(Object event, String... topicOverrides);

}
