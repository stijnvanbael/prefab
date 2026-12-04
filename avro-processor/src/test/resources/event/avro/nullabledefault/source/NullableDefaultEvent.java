package event.avro;

import be.appify.prefab.core.annotations.Default;
import be.appify.prefab.core.annotations.Event;
import org.jspecify.annotations.Nullable;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "nullable-default", format = AvroFormat.class)
public record NullableDefaultEvent(@Nullable @Default("x") String name) {
}
