package be.appify.prefab.core.messaging;

import be.appify.prefab.core.annotations.Event;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;

/**
 * Creates the topics of the concrete event bindings of one platform once the application context has registered all
 * of them. Each messaging module calls this with the topic creation of its own platform.
 */
public final class TopicProvisioning {
    private static final Logger log = LoggerFactory.getLogger(TopicProvisioning.class);

    private TopicProvisioning() {
    }

    /**
     * Provisions every concrete event topic of a platform after registration, including bindings without handlers or
     * publications.
     *
     * @param registry the registry holding the concrete bindings
     * @param platform the platform whose topics are created
     * @param create   creates a single topic on the platform
     * @return the callback to register as a bean
     */
    public static SmartInitializingSingleton of(EventRegistry registry, Event.Platform platform, Consumer<String> create) {
        return () -> {
            var topics = registry.concreteTopicsFor(platform).stream().sorted().toList();
            if (!topics.isEmpty()) {
                log.info("Provisioning {} concrete event topics on {}", topics.size(), platform);
                topics.forEach(create);
            }
        };
    }
}
