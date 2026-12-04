package kafka.avscconsumeronly;

import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "prefab.order.consumer.only", platform = Event.Platform.KAFKA, format = AvroFormat.class)
@Avsc("kafka/avscconsumeronly/OrderCreatedEvent.avsc")
public interface OrderEvent {
}

