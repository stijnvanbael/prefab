package event.avro;

import be.appify.prefab.core.annotations.AvroSchema;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "users", format = AvroFormat.class)
@AvroSchema(name = "UserCreatedV1")
public record UserCreatedWithCustomSchema(String id, String name) implements OverriddenUserEvent {
}

