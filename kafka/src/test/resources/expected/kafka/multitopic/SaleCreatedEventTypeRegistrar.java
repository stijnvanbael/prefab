package kafka.multitopic.infrastructure.event;
import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.messaging.EventRegistryCustomizer;
import kafka.multitopic.Sale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
@Component("kafka_multitopic_SaleCreatedEventTypeRegistrar")
public class SaleCreatedEventTypeRegistrar implements EventRegistryCustomizer {
    private final String[] saleCreatedTopics;
    public SaleCreatedEventTypeRegistrar(
            @Value("${topic.sale.name}") String[] saleCreatedTopics) {
        this.saleCreatedTopics = saleCreatedTopics;
    }
    @Override
    public void customize(EventRegistry registry) {
        for (var topic : saleCreatedTopics) {
            registry.register(topic, Sale.Created.class, JsonFormat.class);
        }
    }
}

