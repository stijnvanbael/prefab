package kafka.avsc.infrastructure.event;
import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.messaging.EventRegistryCustomizer;
import kafka.avsc.OrderCreatedEvent;
import org.springframework.stereotype.Component;
@Component("kafka_avsc_OrderCreatedEventEventTypeRegistrar")
public class OrderCreatedEventEventTypeRegistrar implements EventRegistryCustomizer {
    @Override
    public void customize(EventRegistry registry) {
        registry.register("prefab.order", OrderCreatedEvent.class, AvroFormat.class, event -> event.orderId());
    }
}
