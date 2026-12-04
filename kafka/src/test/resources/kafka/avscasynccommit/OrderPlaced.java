package kafka.avscasynccommit;

import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "orders", platform = Event.Platform.KAFKA, format = AvroFormat.class)
@Avsc("kafka/avscasynccommit/OrderPlacedEvent.avsc")
public interface OrderPlaced {
}

