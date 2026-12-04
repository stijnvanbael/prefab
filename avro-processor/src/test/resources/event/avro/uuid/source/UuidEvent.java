package event.avro;

import be.appify.prefab.core.annotations.Event;
import org.jspecify.annotations.Nullable;
import java.util.UUID;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "uuid", format = AvroFormat.class)
public record UuidEvent(
        UUID id,
        @Nullable UUID parentId
) {
}
