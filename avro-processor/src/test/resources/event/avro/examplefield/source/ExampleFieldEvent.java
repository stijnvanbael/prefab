package event.avro;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.Example;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "example-field", format = AvroFormat.class)
public record ExampleFieldEvent(
        @Example("john-doe") String name,
        int age
) {
}

