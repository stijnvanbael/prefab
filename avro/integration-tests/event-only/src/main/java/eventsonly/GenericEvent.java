package eventsonly;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.core.annotations.Event;

@Event(topic = "strings", format = AvroFormat.class, typeArguments = String.class)
@Event(topic = "integers", format = AvroFormat.class, typeArguments = Integer.class)
public record GenericEvent<T>(T payload) {
}
