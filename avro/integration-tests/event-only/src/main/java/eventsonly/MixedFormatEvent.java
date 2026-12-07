package eventsonly;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.core.annotations.Event;

@Event(topic = "mixed-json", typeArguments = String.class)
@Event(topic = "mixed-avro", format = AvroFormat.class, typeArguments = Integer.class)
public record MixedFormatEvent<T>(T payload) {
}
