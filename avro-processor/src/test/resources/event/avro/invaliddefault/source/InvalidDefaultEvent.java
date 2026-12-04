package event.avro;

import be.appify.prefab.core.annotations.Default;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "invalid-default", format = AvroFormat.class)
public record InvalidDefaultEvent(@Default("many") int count) {
}
