package event.avro;

import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "nested-decimal", format = AvroFormat.class)
@Avsc("event/avro/nesteddecimal/source/NestedDecimalEvent.avsc")
public interface NestedDecimalContract {
}
