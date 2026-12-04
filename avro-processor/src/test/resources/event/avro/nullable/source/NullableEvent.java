package event.avro;

import be.appify.prefab.core.annotations.Event;
import org.jspecify.annotations.Nullable;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "nullable", format = AvroFormat.class)
public record NullableEvent(
        String id,
        String name,
        @Nullable String description
) {
}