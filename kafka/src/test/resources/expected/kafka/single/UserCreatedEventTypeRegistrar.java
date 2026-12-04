package kafka.single.infrastructure.event;
import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.messaging.EventRegistryCustomizer;
import kafka.single.UserCreated;
import org.springframework.stereotype.Component;
@Component("kafka_single_UserCreatedEventTypeRegistrar")
public class UserCreatedEventTypeRegistrar implements EventRegistryCustomizer {
    @Override
    public void customize(EventRegistry registry) {
        registry.register("prefab.user", UserCreated.class, JsonFormat.class, event -> event.user().id());
    }
}

