package kafka.avscnamespace;

import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.PartitioningKey;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "prefab.shipment", platform = Event.Platform.KAFKA, format = AvroFormat.class)
@Avsc("kafka/avscnamespace/ShipmentDispatched.avsc")
public interface ShipmentEvent {
    @PartitioningKey
    String shipmentId();
}
