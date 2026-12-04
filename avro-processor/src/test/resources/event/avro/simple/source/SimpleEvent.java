package event.avro;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "simple", format = AvroFormat.class)
public record SimpleEvent(
        String name,
        int age,
        double score,
        boolean active
) {
}