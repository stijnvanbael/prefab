package kafka.createorupdate.infrastructure.event;
import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.messaging.EventRegistryCustomizer;
import kafka.createorupdate.MessageEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
@Component("kafka_createorupdate_MessageEventEventTypeRegistrar")
public class MessageEventEventTypeRegistrar implements EventRegistryCustomizer {
    private final String[] messageEventTopics;
    public MessageEventEventTypeRegistrar(
            @Value("${topic.message.name}") String[] messageEventTopics) {
        this.messageEventTopics = messageEventTopics;
    }
    @Override
    public void customize(EventRegistry registry) {
        for (var topic : messageEventTopics) {
            registry.register(topic, MessageEvent.class, JsonFormat.class);
        }
    }
}

