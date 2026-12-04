package kafka.avsc;

import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.PartitioningKey;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "prefab.order", platform = Event.Platform.KAFKA, format = AvroFormat.class)
@Avsc("kafka/avsc/OrderCreatedEvent.avsc")
public interface OrderCreated {
    @PartitioningKey
    String orderId();
}