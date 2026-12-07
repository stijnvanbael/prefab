package eventsonly;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.core.annotations.Event;
import eventsonly.detail.Address;

@Event(topic = "orders", format = AvroFormat.class)
public record OrderCreated(String id, Address address) {
}
