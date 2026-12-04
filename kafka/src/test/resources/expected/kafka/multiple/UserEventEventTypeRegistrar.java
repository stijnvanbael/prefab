package kafka.multiple.infrastructure.event;
import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.messaging.EventRegistryCustomizer;
import kafka.multiple.UserEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
@Component("kafka_multiple_UserEventEventTypeRegistrar")
public class UserEventEventTypeRegistrar implements EventRegistryCustomizer {
    private final String[] userEventTopics;
    public UserEventEventTypeRegistrar(
            @Value("${topic.user.name}") String[] userEventTopics) {
        this.userEventTopics = userEventTopics;
    }
    @Override
    public void customize(EventRegistry registry) {
        for (var topic : userEventTopics) {
            registry.register(topic, UserEvent.class, JsonFormat.class, event -> event.id());
        }
    }
}

