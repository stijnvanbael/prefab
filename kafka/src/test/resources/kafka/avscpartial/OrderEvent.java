package kafka.avscpartial;
import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.avro.format.AvroFormat;
@Event(topic = "prefab.order", platform = Event.Platform.KAFKA, format = AvroFormat.class)
@Avsc({"kafka/avscpartial/OrderCreatedEvent.avsc", "kafka/avscpartial/OrderShippedEvent.avsc"})
public interface OrderEvent {
}
