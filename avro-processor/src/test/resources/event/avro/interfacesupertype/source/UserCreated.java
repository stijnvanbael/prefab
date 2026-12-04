package event.avro;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "users", format = AvroFormat.class)
public record UserCreated(String id, String name) implements UserEvent {
}

