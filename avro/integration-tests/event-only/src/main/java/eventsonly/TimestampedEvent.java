package eventsonly;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.core.annotations.Event;
import java.time.Instant;

@Event(topic = "timestamps", format = AvroFormat.class)
public record TimestampedEvent(String id, Instant occurredAt) {
}
