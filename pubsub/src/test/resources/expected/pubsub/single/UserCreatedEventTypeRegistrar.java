package pubsub.single.infrastructure.event;

import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.messaging.EventRegistryCustomizer;
import org.springframework.stereotype.Component;
import pubsub.single.UserCreated;

@Component("pubsub_single_UserCreatedEventTypeRegistrar")
public class UserCreatedEventTypeRegistrar implements EventRegistryCustomizer {
    @Override
    public void customize(EventRegistry registry) {
        registry.register("user", UserCreated.class, JsonFormat.class, event -> event.user().id());
    }
}

