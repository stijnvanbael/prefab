package kafka.avscaggregate.infrastructure.kafka;

import be.appify.prefab.core.messaging.EventRegistry;
import kafka.avscaggregate.OrderCreatedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class OrderCreatedEventKafkaProducer {
    private static final Logger log = LoggerFactory.getLogger(OrderCreatedEventKafkaProducer.class);

    private final KafkaTemplate<String, Object> kafkaTemplate;

    private final EventRegistry eventRegistry;

    private final String topic;

    public OrderCreatedEventKafkaProducer(KafkaTemplate<String, Object> kafkaTemplate, EventRegistry eventRegistry) {
        this.kafkaTemplate = kafkaTemplate;
        this.eventRegistry = eventRegistry;
        this.topic = "prefab.order";
    }

    @EventListener
    public void publish(OrderCreatedEvent event) {
        log.debug("Publishing event {} on topic {}", event, topic);
        kafkaTemplate.send(topic, eventRegistry.keyFor(event).orElse(null), event).join();
    }
}
