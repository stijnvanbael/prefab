package eventsonly;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.core.annotations.Event;

@Event(topic = "reverse-avro", format = AvroFormat.class, typeArguments = Integer.class)
@Event(topic = "reverse-json", typeArguments = String.class)
public record ReverseMixedFormatEvent<T>(T payload) {
}
