package event.avro;

import be.appify.prefab.core.annotations.Doc;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "doc-field", format = AvroFormat.class)
public record DocFieldEvent(
        @Doc("The full name of the person") String name,
        int age
) {
}

