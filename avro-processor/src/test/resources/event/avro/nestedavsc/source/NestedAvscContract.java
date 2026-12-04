package event.avro;

import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "nested-avsc", format = AvroFormat.class)
@Avsc("event/avro/nestedavsc/source/NestedAvscEvent.avsc")
public interface NestedAvscContract {
}

